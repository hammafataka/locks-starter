package dev.mfataka.locks.core.factory;

import java.time.Duration;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import lombok.SneakyThrows;

import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.api.service.JdbcService;
import dev.mfataka.locks.core.AbstractLockTest;
import dev.mfataka.locks.core.locker.distibuted.SimpleDistributedLock;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 29.04.2025 15:26
 */
public class DistributedLockRegistryClearingTest extends AbstractLockTest {

    @Autowired
    private DistributedLockRegistry reliableLocks;

    @Autowired
    private JdbcService jdbcService;


    @Test
    @SneakyThrows
    void cleanAllDuration() {
        Assertions.assertEquals(6, LockRegistry.existingLocks().size());
        //create lockers and lock
        for (int i = 0; i < 5; i++) {
            LockRegistry.getSimpleLock().get("" + i)
                    .accept(() -> {
                    })
                    .get();
        }
        final var distributedLock = SimpleDistributedLock.create(jdbcService, LockContext.cleanable("test"));
        LockRegistry.lockFactories.put("test", distributedLock);
        final var distLock = distributedLock.get("dist_lock");
        distLock.tryLock();
        distLock.releaseLock();
        Assertions.assertEquals(7, LockRegistry.existingLocks().size());
        Thread.sleep(5_000);
        final var cleaned = reliableLocks.cleanAll(Duration.ofSeconds(4));
        Assertions.assertEquals(5, cleaned);
        Assertions.assertEquals(7, LockRegistry.existingLocks().size());

    }

}
