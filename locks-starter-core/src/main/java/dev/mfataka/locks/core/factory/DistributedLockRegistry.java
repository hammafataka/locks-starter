package dev.mfataka.locks.core.factory;

import javax.annotation.concurrent.ThreadSafe;

import dev.mfataka.locks.api.DistributedLocker;
import dev.mfataka.locks.api.ReactiveDistributedLocker;
import dev.mfataka.locks.api.factory.DistributedLock;
import dev.mfataka.locks.api.factory.ReactiveDistributedLock;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 17.04.2025 15:26
 */
@ThreadSafe
public interface DistributedLockRegistry extends LockRegistry {

    DistributedLocker createDistributedLocker(final String lockName);

    ReactiveDistributedLocker createReactiveDistributedLocker(final String lockName);

    DistributedLock distributedLock();

    ReactiveDistributedLock reactiveDistributedLock();

}
