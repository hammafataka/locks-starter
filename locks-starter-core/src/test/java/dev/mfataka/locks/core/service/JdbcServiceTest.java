package dev.mfataka.locks.core.service;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import dev.mfataka.locks.api.db.DistributedLocksTable;
import dev.mfataka.locks.api.enums.LockMode;
import dev.mfataka.locks.api.service.JdbcService;
import dev.mfataka.locks.core.AbstractLockTest;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 29.04.2025 14:27
 */
public class JdbcServiceTest extends AbstractLockTest {

    @Autowired
    private JdbcService jdbcService;

    @Autowired
    private NamedParameterJdbcTemplate jdbcTemplate;

    private final String lockName = "test-lock";
    private final String ownerId = "test-owner";

    @BeforeEach
    void setUp() {
        jdbcService.deleteAllLocks(); // Clean before each test
    }

    @Test
    void testInsertLockAndIsLocked() {
        boolean inserted = jdbcService.tryLock(lockName, ownerId);
        assertTrue(inserted, "Lock should be inserted successfully");
        assertTrue(jdbcService.isLocked(lockName), "Lock should exist");
    }

    @Test
    void testInsertDuplicateLockFails() {
        jdbcService.tryLock(lockName, ownerId);
        boolean insertedAgain = jdbcService.tryLock(lockName, ownerId);
        assertFalse(insertedAgain, "Inserting the same lock should fail");
    }

    @Test
    void testIsLockedBy() {
        jdbcService.tryLock(lockName, ownerId);
        assertTrue(jdbcService.isLockedBy(lockName, ownerId), "Lock should belong to the owner");
        assertFalse(jdbcService.isLockedBy(lockName, "other-owner"), "Lock should not belong to different owner");
    }

    @Test
    void testDeleteLockByNameAndOwner() {
        jdbcService.tryLock(lockName, ownerId);
        jdbcService.deleteLock(lockName, ownerId);
        assertFalse(jdbcService.isLocked(lockName), "Lock should be deleted");
    }

    @Test
    void testDeleteLockByNameOnly() {
        jdbcService.tryLock(lockName, ownerId);
        jdbcService.deleteLock(lockName);
        assertFalse(jdbcService.isLocked(lockName), "Lock should be deleted");
    }

    @Test
    void testCleanExpiredLocks() throws InterruptedException {
        jdbcService.tryLock(lockName, ownerId);

        Thread.sleep(2000); // wait a bit to simulate expiration

        long deleted = jdbcService.cleanExpiredLocks(Duration.ofSeconds(1));
        assertEquals(1, deleted, "One lock should be expired and deleted");
    }

    @Test
    void testExistingLocksCount() {
        jdbcService.tryLock(lockName, ownerId);
        int count = jdbcService.existingLocksCount();
        assertEquals(1, count, "There should be 1 existing lock");
    }

    @Test
    void testDeleteAllLocks() {
        jdbcService.tryLock(lockName, ownerId);
        jdbcService.tryLock("another-lock", "another-owner");

        final var deleted = jdbcService.deleteAllLocks();
        assertTrue(deleted >= 0, "Delete all should succeed (H2 returns 0 if nothing)");
        final var remaining = jdbcService.existingLocksCount();
        assertEquals(0, remaining, "No locks should remain");
    }

    @Test
    void testElapsedTime() throws InterruptedException {
        jdbcService.tryLock(lockName, ownerId);
        Thread.sleep(1500);
        final var elapsed = jdbcService.elapsedTime(lockName);

        // Regression: must be at least 1 second (we slept 1.5s)
        assertTrue(elapsed >= 1,
                () -> "elapsedTime should be >= 1s after sleeping 1.5s, was " + elapsed);

        // Regression: must not be wildly inflated (should be < 10s)
        assertTrue(elapsed < 10,
                () -> "elapsedTime should be < 10s, was " + elapsed
                        + " — possible epoch-millis vs epoch-seconds mismatch");
    }

    @Test
    void testElapsedTimeThrowsWhenLockDoesNotExist() {
        assertThrows(org.springframework.dao.EmptyResultDataAccessException.class,
                () -> jdbcService.elapsedTime("nonexistent-lock"),
                "elapsedTime for missing lock should throw EmptyResultDataAccessException");
    }


    @Test
    void lockedAtShouldEqualUnixTimestamp() {
        jdbcService.tryLock(lockName, ownerId);

        var params = new MapSqlParameterSource().addValue("name", lockName);

        // Single query: compare stored locked_at against UNIX_TIMESTAMP()
        // evaluated by the DB right now.
        var row = jdbcTemplate.queryForMap(
                "SELECT " + DistributedLocksTable.LOCKED_AT + " AS locked_at,"
                        + "       UNIX_TIMESTAMP() AS sql_unix_ts"
                        + " FROM " + DistributedLocksTable.TABLE
                        + " WHERE " + DistributedLocksTable.NAME + " = :name",
                params);

        long lockedAt = ((Number) row.get("locked_at")).longValue();
        long sqlUnixTs = ((Number) row.get("sql_unix_ts")).longValue();

        long delta = Math.abs(lockedAt - sqlUnixTs);
        assertTrue(delta <= 1,
                () -> "locked_at=" + lockedAt
                        + " vs UNIX_TIMESTAMP()=" + sqlUnixTs
                        + " (delta=" + delta + "s)"
                        + " — if delta is huge, locked_at was not epoch seconds");
    }

    @Test
    void testFindAll() {
        final var inserted = jdbcService.tryLock(lockName, ownerId);
        Assertions.assertTrue(inserted, "Inserted lock should exist");

        final var lockers = jdbcService.findAll(LockMode.BLOCKING);
        assertFalse(lockers.isEmpty(), "Should find at least one locker");
        assertEquals(lockName, lockers.get(0).getLockName(), "Lock name should match");
    }
}
