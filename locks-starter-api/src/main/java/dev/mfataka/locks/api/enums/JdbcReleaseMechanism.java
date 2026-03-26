package dev.mfataka.locks.api.enums;

public enum JdbcReleaseMechanism {
    /**
     * keep all lock records of locks in database, uses new column value for tracking.
     */
    KEEP,
    /**
     * delete lock record for releasing functionality
     */
    DELETE;

    public static final JdbcReleaseMechanism DEFAULT = JdbcReleaseMechanism.DELETE;
}