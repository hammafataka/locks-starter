package dev.mfataka.locks.api.db;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 30.01.2026 16:41
 */
public final class DistributedLocksTable {

    private DistributedLocksTable() {
    }

    // table
    public static final String TABLE = "distributed_locks";

    // columns
    public static final String NAME = "name";
    public static final String OWNER = "owner";
    public static final String LOCKED_AT = "locked_at";
    public static final String IS_LOCKED = "is_locked";
}