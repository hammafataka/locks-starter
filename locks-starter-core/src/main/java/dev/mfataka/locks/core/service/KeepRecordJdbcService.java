package dev.mfataka.locks.core.service;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;

import javax.sql.DataSource;

import dev.mfataka.locks.core.utils.LockerUtils;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import dev.mfataka.locks.api.Locker;
import dev.mfataka.locks.api.db.DistributedLocksTable;
import dev.mfataka.locks.api.enums.JdbcReleaseMechanism;
import dev.mfataka.locks.api.enums.LockMode;
import dev.mfataka.locks.api.exception.LockOperationException;
import dev.mfataka.locks.api.service.JdbcService;
import dev.mfataka.locks.api.utils.LockLog;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 30.01.2026 16:15
 */
@Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRES_NEW)
public class KeepRecordJdbcService implements JdbcService {
    private static final LockLog log = LockLog.of(KeepRecordJdbcService.class);

    private final DataSource dataSource;
    private final NamedParameterJdbcTemplate jdbcTemplate;

    public KeepRecordJdbcService(final DataSource dataSource, final NamedParameterJdbcTemplate jdbcTemplate) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
    }

    public void ensureLockTableExists() throws LockOperationException {
        try (var conn = dataSource.getConnection()) {
            log.debugIfEnabled("ensuring table exists");
            conn.prepareStatement("""
                    CREATE TABLE IF NOT EXISTS %s (
                        %s VARCHAR(100) PRIMARY KEY,
                        %s VARCHAR(100),
                        %s BIGINT,
                        %s BOOLEAN NOT NULL
                    )
                    """.formatted(
                    DistributedLocksTable.TABLE,
                    DistributedLocksTable.NAME,
                    DistributedLocksTable.OWNER,
                    DistributedLocksTable.LOCKED_AT,
                    DistributedLocksTable.IS_LOCKED
            )).execute();
        } catch (Throwable e) {
            log.debugIfEnabled("failed to ensure the table exists, ", e);
            throw new LockOperationException("Failed to ensure lock table exists", e);
        }
    }

    public boolean tryLock(final String name, final String ownerId) {
        try {
            final var params = new MapSqlParameterSource()
                    .addValue("name", name)
                    .addValue("owner", ownerId)
                    .addValue("lockedAt", LockerUtils.currentUnixTimeSeconds());

            int updated = jdbcTemplate.update("""
                    UPDATE %s
                    SET %s = :owner,
                        %s = :lockedAt,
                        %s = true
                    WHERE %s = :name
                      AND %s = false
                    """.formatted(
                    DistributedLocksTable.TABLE,
                    DistributedLocksTable.OWNER,
                    DistributedLocksTable.LOCKED_AT,
                    DistributedLocksTable.IS_LOCKED,
                    DistributedLocksTable.NAME,
                    DistributedLocksTable.IS_LOCKED
            ), params);

            if (updated > 0) {
                log.debugIfEnabled("acquired existing lock [{}] by update", name);
                return true;
            }

            int inserted = jdbcTemplate.update("""
                    INSERT INTO %s (%s, %s, %s, %s)
                    VALUES (:name, :owner, :lockedAt, true)
                    """.formatted(
                    DistributedLocksTable.TABLE,
                    DistributedLocksTable.NAME,
                    DistributedLocksTable.OWNER,
                    DistributedLocksTable.LOCKED_AT,
                    DistributedLocksTable.IS_LOCKED
            ), params);

            boolean result = inserted > 0;
            if (result) {
                log.debugIfEnabled("acquired new lock [{}] by insert", name);
            }
            return result;
        } catch (Throwable e) {
            log.debugIfEnabled("could not acquire lock [{}] (concurrent insert or already locked)", name, e);
            return false;
        }
    }

    public boolean isLocked(final String name) {
        return count("""
                SELECT COUNT(*)
                FROM %s
                WHERE %s = :name AND %s = true
                """.formatted(
                DistributedLocksTable.TABLE,
                DistributedLocksTable.NAME,
                DistributedLocksTable.IS_LOCKED
        ), new MapSqlParameterSource().addValue("name", name)) > 0;
    }

    public boolean isLockedBy(final String name, final String ownerId) {
        try {
            final var result = count("""
                    SELECT COUNT(*)
                    FROM %s
                    WHERE %s = :name AND %s = :owner AND %s = true
                    """.formatted(
                    DistributedLocksTable.TABLE,
                    DistributedLocksTable.NAME,
                    DistributedLocksTable.OWNER,
                    DistributedLocksTable.IS_LOCKED
            ), new MapSqlParameterSource()
                    .addValue("name", name)
                    .addValue("owner", ownerId)) > 0;

            log.debugIfEnabled("lock [{}] is locked by [{}] with result [{}]", name, ownerId, result);
            return result;
        } catch (Exception e) {
            log.debugIfEnabled("failed to check isLockedBy for lock [{}], owner [{}]", name, ownerId, e);
            return false;
        }
    }

    public boolean releaseLock(final String name, final String ownerId) {
        try {
            final var updated = jdbcTemplate.update("""
                    UPDATE %s
                    SET %s = false
                    WHERE %s = :name
                      AND %s = :owner
                      AND %s = true
                    """.formatted(
                    DistributedLocksTable.TABLE,
                    DistributedLocksTable.IS_LOCKED,
                    DistributedLocksTable.NAME,
                    DistributedLocksTable.OWNER,
                    DistributedLocksTable.IS_LOCKED
            ), new MapSqlParameterSource()
                    .addValue("name", name)
                    .addValue("owner", ownerId));

            final var result = updated > 0;
            log.debugIfEnabled("released lock with result [{}]", result);
            return result;
        } catch (Throwable e) {
            log.debugIfEnabled("failed to release lock [{}] owner [{}]", name, ownerId, e);
            return false;
        }

    }

    public boolean deleteLock(final String name, final String ownerId) {
        final var affected = jdbcTemplate.update("""
                DELETE FROM %s
                WHERE %s = :name AND %s = :owner
                """.formatted(
                DistributedLocksTable.TABLE,
                DistributedLocksTable.NAME,
                DistributedLocksTable.OWNER
        ), new MapSqlParameterSource()
                .addValue("name", name)
                .addValue("owner", ownerId));

        final var result = affected > 0;
        log.debugIfEnabled("deleted lock with result [{}] and ownerId [{}]", result, ownerId);
        return result;
    }

    public boolean deleteLock(final String name) {
        final var affected = jdbcTemplate.update("""
                DELETE FROM %s
                WHERE %s = :name
                """.formatted(
                DistributedLocksTable.TABLE,
                DistributedLocksTable.NAME
        ), new MapSqlParameterSource().addValue("name", name));
        final var result = affected > 0;
        log.debugIfEnabled("deleted lock with result [{}]", result);
        return result;
    }

    public long cleanExpiredLocks(final Duration maxAge) {
        long removed = jdbcTemplate.update("""
                DELETE FROM %s
                WHERE %s = true
                  AND %s < :expiredAt
                """.formatted(
                DistributedLocksTable.TABLE,
                DistributedLocksTable.IS_LOCKED,
                DistributedLocksTable.LOCKED_AT
        ), new MapSqlParameterSource().addValue("expiredAt", LockerUtils.currentUnixTimeSeconds() - maxAge.getSeconds()));

        if (removed > 0) {
            log.debugIfEnabled("Expired lock cleanup: removed {} stale locks", removed);
        }
        return removed;
    }

    public int existingLocksCount() {
        return count("""
                SELECT COUNT(*)
                FROM %s
                """.formatted(DistributedLocksTable.TABLE), new MapSqlParameterSource());
    }

    public int deleteAllLocks() {
        return jdbcTemplate.update("""
                DELETE FROM %s
                """.formatted(DistributedLocksTable.TABLE), new HashMap<>());
    }

    @Override
    public long elapsedTime(final String lockName) {
        final var parameters = new MapSqlParameterSource().addValue("name", lockName);

        final var lockedAt = jdbcTemplate.queryForObject("""
            SELECT %s
            FROM %s
            WHERE %s = :name
            """.formatted(
                DistributedLocksTable.LOCKED_AT,
                DistributedLocksTable.TABLE,
                DistributedLocksTable.NAME
        ), parameters, Long.class);

        return lockedAt != null ? LockerUtils.currentUnixTimeSeconds() - lockedAt : 0L;
    }

    @Override
    public List<Locker> findAll(final LockMode lockMode) {
        return jdbcTemplate.query("""
                        SELECT %s, %s
                        FROM %s
                        """.formatted(
                        DistributedLocksTable.NAME,
                        DistributedLocksTable.LOCKED_AT,
                        DistributedLocksTable.TABLE
                ), new HashMap<>(),
                (rs, i) -> Locker.jdbcLocker(
                        rs.getString(DistributedLocksTable.NAME),
                        rs.getLong(DistributedLocksTable.LOCKED_AT),
                        lockMode
                )
        );
    }

    private int count(final String sql, final MapSqlParameterSource params) {
        final var v = jdbcTemplate.queryForObject(sql, params, Integer.class);
        return v != null ? v : 0;
    }

    @Override
    public JdbcReleaseMechanism releaseMechanism() {
        return JdbcReleaseMechanism.KEEP;
    }
}