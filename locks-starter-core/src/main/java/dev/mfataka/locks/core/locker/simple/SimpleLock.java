package dev.mfataka.locks.core.locker.simple;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.concurrent.ThreadSafe;

import lombok.Getter;

import dev.mfataka.locks.api.Locker;
import dev.mfataka.locks.api.base.Lock;
import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.api.enums.LockMode;
import dev.mfataka.locks.api.enums.LockType;
import dev.mfataka.locks.api.factory.AutoHandlerFactory;
import dev.mfataka.locks.core.utils.LockerUtils;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 02.08.2024 13:13
 */
@ThreadSafe
public class SimpleLock implements Lock<SimpleLocker> {

    private final ConcurrentHashMap<String, SimpleLocker> defaultLocks = new ConcurrentHashMap<>();
    @Getter
    private final LockContext lockContext;

    private SimpleLock(final LockContext lockContext) {
        this.lockContext = lockContext;
    }

    public static SimpleLock create(final LockContext factoryContext) {
        return new SimpleLock(factoryContext);
    }


    @Override
    public SimpleLocker get(final String lockName) {
        return defaultLocks.computeIfAbsent(lockName, SimpleLocker::new);
    }

    @Override
    public boolean remove(final String lockName) {
        final var removed = defaultLocks.remove(lockName);
        if (Objects.nonNull(removed)) {
            AutoHandlerFactory.removeHandler(removed);
            return true;
        }
        return false;
    }

    @Override
    public boolean exists(final String lockName) {
        return defaultLocks.containsKey(lockName);
    }

    @Override
    public int clearAllLocks(final Duration maxAge) {
        return LockerUtils.clearLocksAtomic(defaultLocks, simpleLocker -> simpleLocker.isExpired(maxAge));
    }

    @Override
    public int clearAllLocks() {
        return LockerUtils.clearLocksAtomic(defaultLocks, SimpleLocker::isReleased);
    }

    @Override
    public int existingLocksCount() {
        return defaultLocks.size();
    }

    @Override
    public Collection<Locker> getLockers() {
        return List.copyOf(defaultLocks.values());
    }

    @Override
    public LockType getLockType() {
        return LockType.LOCAL;
    }

    @Override
    public LockMode getLockMode() {
        return LockMode.BLOCKING;
    }
}
