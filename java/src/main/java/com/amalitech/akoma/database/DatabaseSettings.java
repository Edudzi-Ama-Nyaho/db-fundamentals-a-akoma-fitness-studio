package com.amalitech.akoma.database;

import javax.sql.DataSource;
import org.postgresql.ds.PGSimpleDataSource;

/** Builds the connection to the studio database from environment variables. */
public final class DatabaseSettings {

    static final String URL_VARIABLE = "AKOMA_DB_URL";
    static final String USER_VARIABLE = "AKOMA_DB_USER";
    static final String PASSWORD_VARIABLE = "AKOMA_DB_PASSWORD";
    private static final String DEFAULT_URL =
            "jdbc:postgresql://localhost:5432/akomafitnessdb?currentSchema=akoma";
    private static final String DEFAULT_USER = "postgres";

    private DatabaseSettings() {
    }

    /** The password has no default, so it is never written in the code or committed to Git. */
    public static DataSource fromEnvironment() {
        String password = System.getenv(PASSWORD_VARIABLE);
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("Set the " + PASSWORD_VARIABLE
                    + " environment variable to the database password before running");
        }
        PGSimpleDataSource dataSource = new PGSimpleDataSource();
        dataSource.setURL(valueOrDefault(URL_VARIABLE, DEFAULT_URL));
        dataSource.setUser(valueOrDefault(USER_VARIABLE, DEFAULT_USER));
        dataSource.setPassword(password);
        return dataSource;
    }

    private static String valueOrDefault(String variable, String defaultValue) {
        String value = System.getenv(variable);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}
