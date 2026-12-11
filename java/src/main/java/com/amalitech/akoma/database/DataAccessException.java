package com.amalitech.akoma.database;

/** The database could not be reached or failed for a reason that isn't a business rule. */
public class DataAccessException extends RuntimeException {

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
