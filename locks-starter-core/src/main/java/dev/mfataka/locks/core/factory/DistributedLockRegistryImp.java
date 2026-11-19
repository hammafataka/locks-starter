package dev.mfataka.locks.core.factory;

import java.util.Objects;

import javax.annotation.concurrent.ThreadSafe;

import org.jetbrains.annotations.NotNull;

import dev.mfataka.locks.api.DistributedLocker;
import dev.mfataka.locks.api.Locker;
import dev.mfataka.locks.api.ReactiveDistributedLocker;
import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.api.factory.DistributedLock;
import dev.mfataka.locks.api.factory.ReactiveDistributedLock;
import dev.mfataka.locks.api.service.JdbcService;

/**
 * Database-backed lock registry. Adds JDBC-backed distributed lock creation on top of the local
 * cleanup / factory capabilities inherited from {@link LocalLockRegistryImp}. It is wired only when
 * database-backed locks are enabled ({@code locks.starter.distributed-enabled=true}) and therefore
 * always has a usable {@link JdbcService}.
 *
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 17.04.2025 13:48
 */
@ThreadSafe
public class DistributedLockRegistryImp extends LocalLockRegistryImp implements DistributedLockRegistry {

    private final LockContext reactiveDistributedLockContext;
    private final LockContext distributedLockContext;
    private final JdbcService jdbcService;

    public DistributedLockRegistryImp(final JdbcService jdbcService) {
        this.jdbcService = Objects.requireNonNull(jdbcService,
                "jdbcService must not be null; distributed locks require a DataSource-backed JdbcService");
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
