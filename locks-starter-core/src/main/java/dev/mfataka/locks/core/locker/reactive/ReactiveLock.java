package dev.mfataka.locks.core.locker.reactive;

import java.time.Duration;
import java.util.Collection;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import javax.annotation.concurrent.ThreadSafe;

import lombok.Getter;

import dev.mfataka.locks.api.Locker;
import dev.mfataka.locks.api.ReactiveLocker;
import dev.mfataka.locks.api.base.Lock;
import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.api.enums.LockMode;
import dev.mfataka.locks.api.enums.LockType;
import dev.mfataka.locks.api.factory.AutoHandlerFactory;
import dev.mfataka.locks.core.utils.LockerUtils;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 20.03.2023 15:19
 */
@ThreadSafe
public class ReactiveLock implements Lock<ReactiveLocker> {
    public static final String DEFAULT_LOCK_KEY = "DEFAULT_REACTIVE_LOCK";

    private final ConcurrentHashMap<String, ReactiveLocker> reactiveLockers = new ConcurrentHashMap<>();
    @Getter
    private final LockContext lockContext;

    private ReactiveLock(final LockContext lockContext) {
        this.lockContext = lockContext;
    }


    public static ReactiveLock create(final LockContext context) {
        return new ReactiveLock(context);
    }

    @Override
    public ReactiveLocker get(final String lockName) {
        return getOrCreateLock(lockName);
    }


    public ReactiveLocker getOrCreateLock() {
        return getOrCreateLock(DEFAULT_LOCK_KEY);
    }

    public ReactiveLocker getOrCreateLock(final String name) {
        return reactiveLockers.computeIfAbsent(name, DefaultReactiveLocker::of);
    }


    public boolean remove(final String key) {
        final var reactiveLock = reactiveLockers.get(key);
        if (Objects.isNull(reactiveLock)) {
            return false;
        }
        final var lock = reactiveLock.getLock();
        AutoHandlerFactory.removeHandler(lock);
        final var result = reactiveLockers.remove(key);
        return result != null;
    }

    public boolean exists(final String key) {
        return reactiveLockers.containsKey(key);
    }

    @Override
    public int clearAllLocks(final Duration maxAge) {
        return LockerUtils.clearLocksAtomic(reactiveLockers, reactiveLocker -> reactiveLocker.isExpired(maxAge));
    }

    @Override
    public int clearAllLocks() {
        return LockerUtils.clearLocksAtomic(reactiveLockers, reactiveLocker -> reactiveLocker.getLock().isReleased());
    }

    @Override
    public int existingLocksCount() {
        return reactiveLockers.size();
    }

    @Override
    public Collection<Locker> getLockers() {
        return reactiveLockers.values()
                .stream()
                .map(r -> (Locker) r)
                .toList();
    }

    @Override
    public LockType getLockType() {
        return LockType.LOCAL;
    }

    @Override
    public LockMode getLockMode() {
        return LockMode.REACTIVE;
    }

}
