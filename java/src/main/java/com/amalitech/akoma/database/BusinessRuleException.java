package com.amalitech.akoma.database;

/** The database refused a change because it would break one of the studio's rules. */
public class BusinessRuleException extends Exception {

    public BusinessRuleException(String message, Throwable cause) {
        super(message, cause);
    }

    public BusinessRuleException(String message) {
        super(message);
    }
}
