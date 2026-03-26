package dev.mfataka.locks.core.factory;

import java.time.Duration;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import javax.annotation.concurrent.ThreadSafe;

import org.jetbrains.annotations.NotNull;

import dev.mfataka.locks.api.DistributedLocker;
import dev.mfataka.locks.api.Locker;
import dev.mfataka.locks.api.ReactiveDistributedLocker;
import dev.mfataka.locks.api.base.Lock;
import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.api.factory.DistributedLock;
import dev.mfataka.locks.api.factory.ReactiveDistributedLock;
import dev.mfataka.locks.api.service.JdbcService;
import dev.mfataka.locks.api.utils.LockLog;
import dev.mfataka.locks.core.descriptor.LockDescriptor;

/**
 * @author HAMMA FATAKA
 */
@ThreadSafe
public class DistributedLockRegistryImp implements DistributedLockRegistry {
    private static final LockLog log = LockLog.of(DistributedLockRegistry.class);

    private final LockContext reactiveDistributedLockContext;
    private final LockContext distributedLockContext;
    private final JdbcService jdbcService;

    public DistributedLockRegistryImp(final JdbcService jdbcService) {
        this.jdbcService = jdbcService;
        this.distributedLockContext = buildContext(DistributedLock.class);
        this.reactiveDistributedLockContext = buildContext(ReactiveDistributedLock.class);
    }

    @Override
    public DistributedLocker createDistributedLocker(final String lockName) {
        final var distributedLocker = (DistributedLocker) getLockerFromFactories(false, lockName);
        log.debugIfEnabled("Created distributed lock {}", lockName);
        return distributedLocker;
    }

    @Override
    public ReactiveDistributedLocker createReactiveDistributedLocker(final String lockName) {
        final var reactiveDistributedLocker = (ReactiveDistributedLocker) getLockerFromFactories(true, lockName);
        log.debugIfEnabled("Created reactive distributed lock {}", lockName);
        return reactiveDistributedLocker;
    }

    @Override
    public DistributedLock distributedLock() {
        final var distributedLock = LockRegistry.createDistributedLock(jdbcService, distributedLockContext);
        log.debugIfEnabled("created Distributed lock {}", distributedLock);
        return distributedLock;
    }

    @Override
    public ReactiveDistributedLock reactiveDistributedLock() {
        final var reactiveDistributedLock = LockRegistry.crateReactiveDistributedLock(jdbcService, reactiveDistributedLockContext);
        log.debugIfEnabled("created Reactive lock {}", reactiveDistributedLock);
        return reactiveDistributedLock;
    }


    @Override
    public int cleanAll() {
        final var values = getLockFactories().values();
        values.forEach(Lock::clearAllLocks);
        return values.size();
    }

    @Override
    public int cleanAll(final Duration maxAge) {
        return getLockFactories()
                .values()
                .stream()
                .filter(lock -> lock.getLockContext().isCleanable())
                .mapToInt(lock -> lock.clearAllLocks(maxAge))
                .sum();
    }


    @Override
    public int clean(final LockDescriptor descriptor) {
        log.debugIfEnabled("trying to clean lock {}", descriptor);
        final var lockFactoriesFor = findLockFactoriesFor(descriptor);
        lockFactoriesFor.forEach(Lock::clearAllLocks);
        return lockFactoriesFor.size();
    }


    private @NotNull Set<Lock<?>> findLockFactoriesFor(final LockDescriptor descriptor) {
        return getLockFactories().values()
                .stream()
                .filter(getLockPredicate(descriptor))
                .filter(lock -> lock.getLockContext().isCleanable())
                .collect(Collectors.toSet());
    }

    private static @NotNull Predicate<Lock<?>> getLockPredicate(final LockDescriptor descriptor) {
        final var mode = descriptor.lockMode();
        final var type = descriptor.lockType();
        return factory -> factory.getLockMode() == mode && factory.getLockType() == type;
    }

    private Locker getLockerFromFactories(final boolean isReactive, final String lockName) {
        final var factoryName = isReactive
                ? reactiveDistributedLockContext.factoryName()
                : distributedLockContext.factoryName();
        var factory = getLockFactories().get(factoryName);
        if (factory == null) {
            factory = isReactive ? reactiveDistributedLock() : distributedLock();
        }
        return factory.get(lockName);
    }

    private static @NotNull LockContext buildContext(final Class<?> lockClass) {
        return LockContext.cleanable(STANDARD_PREFIX + lockClass.getSimpleName());
    }

}
