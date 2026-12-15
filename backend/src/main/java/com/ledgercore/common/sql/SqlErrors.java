package com.ledgercore.common.sql;

import java.sql.SQLException;

/** Looks through Spring's exception wrappers for the driver's {@link SQLException}. */
public final class SqlErrors {

    public static final String UNIQUE_VIOLATION = "23505";

    private SqlErrors() {
    }

    /** The SQLSTATE of the first {@link SQLException} in the cause chain, or {@code null}. */
    public static String sqlState(Throwable t) {
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c instanceof SQLException sql && sql.getSQLState() != null) {
                return sql.getSQLState();
            }
        }
        return null;
    }

    /** {@code true} if this is a unique violation of the named constraint or unique index. */
    public static boolean isUniqueViolation(Throwable t, String constraintName) {
        if (!UNIQUE_VIOLATION.equals(sqlState(t))) {
            return false;
        }
        for (Throwable c = t; c != null; c = c.getCause()) {
            if (c.getMessage() != null && c.getMessage().contains(constraintName)) {
                return true;
            }
        }
        return false;
    }
}
