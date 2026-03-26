package dev.mfataka.locks.core.service;

import java.sql.SQLException;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;

import javax.sql.DataSource;

import org.springframework.dao.DataIntegrityViolationException;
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
 */

@Transactional(isolation = Isolation.READ_COMMITTED, propagation = Propagation.REQUIRES_NEW)
public class DeleteRecordJdbcService implements JdbcService {
    private static final LockLog log = LockLog.of(DeleteRecordJdbcService.class);

    private final DataSource dataSource;
    private final NamedParameterJdbcTemplate jdbcTemplate;

    public DeleteRecordJdbcService(final DataSource dataSource, final NamedParameterJdbcTemplate jdbcTemplate) {
        this.dataSource = dataSource;
        this.jdbcTemplate = jdbcTemplate;
    }

    public void ensureLockTableExists() throws LockOperationException {
        log.debugIfEnabled("Checking if {} table exists", DistributedLocksTable.TABLE);
        try (var conn = dataSource.getConnection()) {
            conn.prepareStatement("""
                    CREATE TABLE IF NOT EXISTS %s (
                        %s VARCHAR(100) PRIMARY KEY,
                        %s VARCHAR(100),
                        %s BIGINT
                    )
                    """.formatted(
                    DistributedLocksTable.TABLE,
                    DistributedLocksTable.NAME,
                    DistributedLocksTable.OWNER,
                    DistributedLocksTable.LOCKED_AT
            )).execute();
        } catch (SQLException e) {
            log.debugIfEnabled("failed to ensure lock table exists", e);
            throw new LockOperationException("Failed to ensure lock table exists", e);
        }
    }

    public boolean tryLock(final String name, final String ownerId) {
        try {
            log.debugIfEnabled("inserting lock with name [{}]", name);
            return jdbcTemplate.update("""
                            INSERT INTO %s (%s, %s, %s)
                            VALUES (:name, :owner, UNIX_TIMESTAMP())
                            """.formatted(
                            DistributedLocksTable.TABLE,
                            DistributedLocksTable.NAME,
                            DistributedLocksTable.OWNER,
                            DistributedLocksTable.LOCKED_AT
                    ), new MapSqlParameterSource()
                            .addValue("name", name)
                            .addValue("owner", ownerId)
            ) > 0;
        } catch (DataIntegrityViolationException e) {
            log.debugIfEnabled("failed to insert lock with name [{}]", name, e);
            return false;
        }
    }

    public boolean isLocked(final String name) {
        return count("""
                SELECT COUNT(*)
                FROM %s
                WHERE %s = :name
                """.formatted(
                DistributedLocksTable.TABLE,
                DistributedLocksTable.NAME
        ), new MapSqlParameterSource().addValue("name", name)) > 0;
    }

    public boolean isLockedBy(final String name, final String ownerId) {
        final var result = count("""
                SELECT COUNT(*)
                FROM %s
                WHERE %s = :name AND %s = :owner
                """.formatted(
                DistributedLocksTable.TABLE,
                DistributedLocksTable.NAME,
                DistributedLocksTable.OWNER
        ), new MapSqlParameterSource()
                .addValue("name", name)
                .addValue("owner", ownerId)) > 0;
        log.debugIfEnabled("lock [{}] is locked by [{}] with result [{}]", name, ownerId, result);
        return result;
    }

    @Override
    public boolean releaseLock(final String name, final String ownerId) {
        return deleteLock(name, ownerId);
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
        log.debugIfEnabled("deleted lock with result [{}] and owner [{}]", result, ownerId);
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
                WHERE %s < (UNIX_TIMESTAMP() - :ttl)
                """.formatted(
                DistributedLocksTable.TABLE,
                DistributedLocksTable.LOCKED_AT
        ), new MapSqlParameterSource().addValue("ttl", maxAge.getSeconds()));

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

        final var elapsedSeconds = jdbcTemplate.queryForObject("""
                SELECT (UNIX_TIMESTAMP() - %s)
                FROM %s
                WHERE %s = :name
                """.formatted(
                DistributedLocksTable.LOCKED_AT,
                DistributedLocksTable.TABLE,
                DistributedLocksTable.NAME
        ), parameters, Long.class);

        return elapsedSeconds != null ? elapsedSeconds : 0L;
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
                ),
                new HashMap<>(),
                (rs, rowNum) -> Locker.jdbcLocker(
                        rs.getString(DistributedLocksTable.NAME),
                        rs.getLong(DistributedLocksTable.LOCKED_AT),
                        lockMode
                )
        );
    }

    @Override
    public JdbcReleaseMechanism releaseMechanism() {
        return JdbcReleaseMechanism.DELETE;
    }

    private int count(final String sql, final MapSqlParameterSource params) {
        final Integer v = jdbcTemplate.queryForObject(sql, params, Integer.class);
        return v != null ? v : 0;
    }
}
