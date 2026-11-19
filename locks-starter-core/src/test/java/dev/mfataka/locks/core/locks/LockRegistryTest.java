package dev.mfataka.locks.core.locks;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.core.factory.LockRegistry;
import dev.mfataka.locks.core.service.DeleteRecordJdbcService;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 28.04.2025 11:14
 */
public class LockRegistryTest {
    @BeforeEach
    void setUp() {
        LockRegistry.lockFactories.clear(); // Clean before each test
    }


    @Test
    public void getSimpleLock() {
        final var simpleLock = LockRegistry.getSimpleLock();
        Assertions.assertNotNull(simpleLock);
    }

    @Test
    public void getReactiveLock() {
        final var reactiveLock = LockRegistry.getReactiveLock();
        Assertions.assertNotNull(reactiveLock);
    }

    @Test
    public void getDefaultJvmLock() {
        final var defaultJvmLock = LockRegistry.getSimpleJvmLock();
        Assertions.assertNotNull(defaultJvmLock);
    }


    @Test
    public void createDistributedLock() {
        final var context = LockContext.cleanable(getClass().getSimpleName());
        final var jdbcService = new DeleteRecordJdbcService(null, null);
        final var distributedLock = LockRegistry.createDistributedLock(jdbcService, context);
        Assertions.assertNotNull(distributedLock);
    }

    @Test
    public void createReactiveDistributedLock() {
        final var context = LockContext.cleanable(getClass().getSimpleName());
        final var jdbcService = new DeleteRecordJdbcService(null, null);
        final var reactiveDistributedLock = LockRegistry.crateReactiveDistributedLock(jdbcService, context);
        Assertions.assertNotNull(reactiveDistributedLock);
    }
}
