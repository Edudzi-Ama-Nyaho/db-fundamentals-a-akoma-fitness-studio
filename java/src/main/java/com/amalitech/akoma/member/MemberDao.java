package com.amalitech.akoma.member;

import com.amalitech.akoma.database.BusinessRuleException;
import com.amalitech.akoma.database.DataAccessException;
import com.amalitech.akoma.database.SqlRefusals;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;

/** Creates, reads, updates and deletes members, using parameterised queries only. */
public class MemberDao {

    private static final String INSERT_MEMBER = """
            INSERT INTO member (full_name, email, phone, joined_on)
            VALUES (?, ?, ?, ?)
            RETURNING member_id, full_name, email, phone, joined_on""";
    private static final String SELECT_BY_ID = """
            SELECT member_id, full_name, email, phone, joined_on
            FROM member WHERE member_id = ?""";
    private static final String SELECT_BY_EMAIL = """
            SELECT member_id, full_name, email, phone, joined_on
            FROM member WHERE lower(email) = lower(?)""";
    private static final String UPDATE_MEMBER = """
            UPDATE member SET full_name = ?, email = ?, phone = ?
            WHERE member_id = ?""";
    private static final String DELETE_MEMBER = "DELETE FROM member WHERE member_id = ?";

    private final DataSource dataSource;

    public MemberDao(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public Member create(NewMember newMember) throws BusinessRuleException {
        String attempt = "Signing up " + newMember.email();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement insert = connection.prepareStatement(INSERT_MEMBER)) {
            insert.setString(1, newMember.fullName());
            insert.setString(2, newMember.email());
            insert.setString(3, newMember.phone());
            insert.setDate(4, Date.valueOf(newMember.joinedOn()));
            try (ResultSet created = insert.executeQuery()) {
                created.next();
                return toMember(created);
            }
        } catch (SQLException failure) {
            throw refusalOrFault(failure, attempt);
        }
    }

    public Optional<Member> findById(long memberId) {
        return findOne(SELECT_BY_ID, "Reading member " + memberId,
                query -> query.setLong(1, memberId));
    }

    public Optional<Member> findByEmail(String email) {
        return findOne(SELECT_BY_EMAIL, "Reading the member with email " + email,
                query -> query.setString(1, email));
    }

    /** The join date is fixed history, so only name, email and phone can change. */
    public boolean update(Member member) throws BusinessRuleException {
        String attempt = "Updating member " + member.memberId();
        try (Connection connection = dataSource.getConnection();
                PreparedStatement update = connection.prepareStatement(UPDATE_MEMBER)) {
            update.setString(1, member.fullName());
            update.setString(2, member.email());
            update.setString(3, member.phone());
            update.setLong(4, member.memberId());
            return update.executeUpdate() == 1;
        } catch (SQLException failure) {
            throw refusalOrFault(failure, attempt);
        }
    }

    /** Refused for any member with bookings or plan history: that history is never lost. */
    public boolean delete(long memberId) throws BusinessRuleException {
        String attempt = "Deleting member " + memberId;
        try (Connection connection = dataSource.getConnection();
                PreparedStatement delete = connection.prepareStatement(DELETE_MEMBER)) {
            delete.setLong(1, memberId);
            return delete.executeUpdate() == 1;
        } catch (SQLException failure) {
            throw refusalOrFault(failure, attempt);
        }
    }

    private Optional<Member> findOne(String sql, String attempt, Parameters parameters) {
        try (Connection connection = dataSource.getConnection();
                PreparedStatement query = connection.prepareStatement(sql)) {
            parameters.bind(query);
            try (ResultSet found = query.executeQuery()) {
                return found.next() ? Optional.of(toMember(found)) : Optional.empty();
            }
        } catch (SQLException failure) {
            throw new DataAccessException(attempt + " failed: " + failure.getMessage(), failure);
        }
    }

    private static Member toMember(ResultSet row) throws SQLException {
        return new Member(row.getLong("member_id"), row.getString("full_name"),
                row.getString("email"), row.getString("phone"),
                row.getDate("joined_on").toLocalDate());
    }

    /** Returns the rule refusal to throw, or throws a DataAccessException for a real fault. */
    private static BusinessRuleException refusalOrFault(SQLException failure, String attempt) {
        return SqlRefusals.asRuleBroken(failure, attempt).orElseThrow(
                () -> new DataAccessException(attempt + " failed: " + failure.getMessage(),
                        failure));
    }

    /** Sets a query's parameters; lets the read methods share one safe query routine. */
    @FunctionalInterface
    private interface Parameters {
        void bind(PreparedStatement query) throws SQLException;
    }
}
