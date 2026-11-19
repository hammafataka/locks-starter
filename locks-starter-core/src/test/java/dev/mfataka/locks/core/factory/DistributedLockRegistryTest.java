package dev.mfataka.locks.core.factory;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import dev.mfataka.locks.api.service.JdbcService;
import dev.mfataka.locks.core.AbstractLockTest;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 29.04.2025 13:27
 */
public class DistributedLockRegistryTest extends AbstractLockTest {

    private final DistributedLockRegistry reliableLocks;

    @Autowired
    public DistributedLockRegistryTest(final JdbcService jdbcService) {
        this.reliableLocks = new DistributedLockRegistryImp(jdbcService);
    }


    @Test
    void createSimple() {
        final var simple = LockRegistry.createSimpleLocker("simple");
        Assertions.assertNotNull(simple);
    }

    @Test
    void createReactive() {
        final var reactiveLocker = LockRegistry.createReactiveLocker("createReactive");
        Assertions.assertNotNull(reactiveLocker);
    }

    @Test
    void createDistributedLocker() {
        final var distributedLocker = reliableLocks.createDistributedLocker("createDistributed");
        Assertions.assertNotNull(distributedLocker);
    }

    @Test
    void createReactiveDistributedLocker() {
        final var reactiveDistributedLocker = reliableLocks.createReactiveDistributedLocker("createReactiveDistributed");
        Assertions.assertNotNull(reactiveDistributedLocker);
    }

    @Test
    void distributedLock() {
        final var distributedLock = reliableLocks.distributedLock();
        Assertions.assertNotNull(distributedLock);

        final var lockExists = LockRegistry.lockExists(distributedLock.getLockContext().factoryName());
        Assertions.assertTrue(lockExists);

    }

    @Test
    void reactiveDistributedLock() {
        final var reactiveDistributedLock = reliableLocks.reactiveDistributedLock();
        Assertions.assertNotNull(reactiveDistributedLock);
        final var lockExists = LockRegistry.lockExists(reactiveDistributedLock.getLockContext().factoryName());
        Assertions.assertTrue(lockExists);
    }
}
