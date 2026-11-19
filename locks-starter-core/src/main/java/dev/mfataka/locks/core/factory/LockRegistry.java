package dev.mfataka.locks.core.factory;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import javax.annotation.concurrent.ThreadSafe;

import dev.mfataka.locks.api.Locker;
import dev.mfataka.locks.api.ReactiveLocker;
import dev.mfataka.locks.api.base.Lock;
import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.api.factory.DistributedLock;
import dev.mfataka.locks.api.factory.ReactiveDistributedLock;
import dev.mfataka.locks.api.service.JdbcService;
import dev.mfataka.locks.core.descriptor.LockDescriptor;
import dev.mfataka.locks.core.locker.distibuted.SimpleDistributedLock;
import dev.mfataka.locks.core.locker.reactive.ReactiveLock;
import dev.mfataka.locks.core.locker.reactive.distributed.DefaultReactiveDistributedLock;
import dev.mfataka.locks.core.locker.simple.SimpleJvmLock;
import dev.mfataka.locks.core.locker.simple.SimpleLock;
import dev.mfataka.locks.core.locker.simple.SimpleLocker;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 24.04.2025 14:49
 */
@ThreadSafe
public interface LockRegistry {


    String STANDARD_PREFIX = "STANDARD_";

    ReactiveLock REACTIVE_LOCK_FACTORY = ReactiveLock.create(standardLockContextFor(ReactiveLock.class));

    SimpleLock SIMPLE_LOCK_FACTORY = SimpleLock.create(standardLockContextFor(SimpleLock.class));

    SimpleJvmLock DEFAULT_JVM_LOCK_FACTORY = SimpleJvmLock.create(standardLockContextFor(SimpleJvmLock.class));

    Map<String, Lock<?>> lockFactories = Stream.of(REACTIVE_LOCK_FACTORY, SIMPLE_LOCK_FACTORY, DEFAULT_JVM_LOCK_FACTORY)
            .collect(Collectors.toConcurrentMap(lock -> lock.getLockContext().factoryName(), Function.identity()));


    int clean(final LockDescriptor descriptor);

    int cleanAll(Duration maxAge);

    int cleanAll();

    static SimpleLocker createSimpleLocker(final String lockName) {
        return getSimpleLock().get(lockName);
    }

    static ReactiveLocker createReactiveLocker(final String lockName) {
        return getReactiveLock().get(lockName);
    }

    static SimpleLock createSimpleLock(final String key, final LockContext context) {
        return (SimpleLock) lockFactories.computeIfAbsent(key, s -> SimpleLock.create(context));
    }

    static ReactiveLock createReactiveLock(final String key, final LockContext context) {
        return (ReactiveLock) lockFactories.computeIfAbsent(key, s -> ReactiveLock.create(context));
    }


    static ReactiveLock getReactiveLock() {
        return REACTIVE_LOCK_FACTORY;
    }

    static SimpleLock getSimpleLock() {
        return SIMPLE_LOCK_FACTORY;
    }

    static SimpleJvmLock getSimpleJvmLock() {
        return DEFAULT_JVM_LOCK_FACTORY;
    }

    static DistributedLock createDistributedLock(final JdbcService jdbcService, final LockContext lockContext) {
        return (DistributedLock) lockFactories.computeIfAbsent(lockContext.factoryName(), key -> SimpleDistributedLock.create(jdbcService, lockContext));
    }

    static ReactiveDistributedLock crateReactiveDistributedLock(final JdbcService jdbcService, final LockContext lockContext) {
        final var existing = lockFactories.get(lockContext.factoryName());
        if (existing instanceof ReactiveDistributedLock rdl) {
            return rdl;
        }
        final var delegateContext = new LockContext(lockContext.factoryName() + "_reactive", lockContext.isCleanable());
        final var distributedLockFactory = createDistributedLock(jdbcService, delegateContext);
        final var reactiveDistributed = DefaultReactiveDistributedLock.of(distributedLockFactory, lockContext);
        final var previous = lockFactories.putIfAbsent(lockContext.factoryName(), reactiveDistributed);
        return previous instanceof ReactiveDistributedLock rdl ? rdl : reactiveDistributed;
    }


    static Locker findLocker(final String name) {
        return existingLockers()
                .stream()
                .filter(context -> context.getLockName().equals(name))
                .findAny()
                .orElse(null);
    }

    static Lock<?> findLock(final String name) {
        return lockFactories.get(name);
    }

    static boolean lockerExists(final String lockerName) {
        return existingLockers()
                .stream()
                .anyMatch(locker -> locker.getLockName().equals(lockerName));
    }

    static boolean lockExists(final String lockName) {
        return lockFactories.containsKey(lockName);
    }

    static List<LockContext> existingLocks() {
        return lockFactories.values()
                .stream()
                .map(Lock::getLockContext)
                .toList();
    }

    static List<Locker> existingLockers() {
        return lockFactories.values()
                .stream()
                .flatMap(lock -> lock.getLockers().stream())
                .toList();
    }

    default Map<String, Lock<?>> getLockFactories() {
        return lockFactories;
    }

    private static LockContext standardLockContextFor(final Class<?> lockRegistryClass) {
        return LockContext.cleanable(STANDARD_PREFIX + lockRegistryClass.getSimpleName());
    }

}
