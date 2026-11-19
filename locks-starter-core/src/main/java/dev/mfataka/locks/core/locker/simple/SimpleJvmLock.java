package dev.mfataka.locks.core.locker.simple;

import java.time.Duration;
import java.util.Collection;
import java.util.concurrent.ConcurrentHashMap;

import lombok.Getter;

import dev.mfataka.locks.api.Locker;
import dev.mfataka.locks.api.base.Lock;
import dev.mfataka.locks.api.context.LockContext;
import dev.mfataka.locks.api.enums.LockMode;
import dev.mfataka.locks.api.enums.LockType;
import dev.mfataka.locks.core.utils.LockerUtils;


/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 13.09.2023 15:04
 */
public class SimpleJvmLock implements Lock<SimpleJvmLocker> {
    private final ConcurrentHashMap<String, SimpleJvmLocker> jvmLocks = new ConcurrentHashMap<>();

    @Getter
    private final LockContext lockContext;

    private SimpleJvmLock(final LockContext lockContext) {
        this.lockContext = lockContext;
    }

    public static SimpleJvmLock create(final LockContext factoryContext) {
        return new SimpleJvmLock(factoryContext);
    }


    @Override
    public SimpleJvmLocker get(final String lockName) {
        return jvmLocks.computeIfAbsent(lockName, SimpleJvmLocker::new);
    }

    @Override
    public boolean remove(final String lockName) {
        return jvmLocks.remove(lockName) != null;
    }

    public boolean exists(final String key) {
        return jvmLocks.containsKey(key);
    }

    @Override
    public int clearAllLocks(final Duration maxAge) {
        return LockerUtils.clearLocksAtomic(jvmLocks, simpleJvmLocker -> simpleJvmLocker.isExpired(maxAge));
    }

    @Override
    public int clearAllLocks() {
        return LockerUtils.clearLocksAtomic(jvmLocks, SimpleJvmLocker::isReleased);
    }

    @Override
    public int existingLocksCount() {
        return jvmLocks.size();
    }

    @Override
    public Collection<Locker> getLockers() {
        return jvmLocks.values()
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
        return LockMode.BLOCKING;
    }
}
