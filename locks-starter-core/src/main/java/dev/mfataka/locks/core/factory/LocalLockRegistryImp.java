package dev.mfataka.locks.core.factory;

import java.time.Duration;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import javax.annotation.concurrent.ThreadSafe;

import org.jetbrains.annotations.NotNull;

import dev.mfataka.locks.api.base.Lock;
import dev.mfataka.locks.api.utils.LockLog;
import dev.mfataka.locks.core.descriptor.LockDescriptor;

/**
 * Local (non-distributed) lock registry. Owns cleanup of the shared lock-factory map and backs
 * {@code @SimpleLocked} / {@code @ReactiveLocked} (JVM) locks — none of which require a
 * {@code DataSource}. This is the {@link LockRegistry} that is wired when database-backed /
 * distributed locks are disabled ({@code locks.starter.distributed-enabled=false}).
 * <p>
 * {@link DistributedLockRegistryImp} extends it to add the JDBC-backed distributed capability.
 *
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 17.04.2025 13:48
 */
@ThreadSafe
public class LocalLockRegistryImp implements LockRegistry {
    protected static final LockLog log = LockLog.of(LockRegistry.class);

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
}
