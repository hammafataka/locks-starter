package dev.mfataka.locks.core.locker.simple;

import java.time.Duration;

import javax.annotation.concurrent.ThreadSafe;

import org.slf4j.Logger;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

import dev.mfataka.locks.api.base.BaseLocker;
import dev.mfataka.locks.api.enums.LockMode;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 21.03.2023 13:34
 */
@ThreadSafe
@RequiredArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class SimpleLockSupport implements BaseLocker {
    private boolean locked;
    private long ownerThreadId;
    private final Logger log;

    protected final String lockName;
    protected long lastLockedAt;

    @Override
    public synchronized boolean tryLock() {
        if (locked) {
            log.debug("lock [{}] is held by thread [{}], current thread [{}] cannot acquire", lockName, ownerThreadId, Thread.currentThread().getName());
            return false;
        }
        locked = true;
        lastLockedAt = System.currentTimeMillis() / 1000L;
        ownerThreadId = Thread.currentThread().getId();
        log.debug("lock [{}] acquired at [{}] by thread [{}]",
                lockName, lastLockedAt, Thread.currentThread().getName());
        return true;
    }

    @Override
    public synchronized boolean obtainLock(final Duration timeout) throws InterruptedException {
        if (Thread.interrupted()) {
            throw new InterruptedException();
        }
        if (tryLock()) {
            return true;
        }
        return lockWithTime(timeout);
    }

    private synchronized boolean lockWithTime(final Duration timeout) throws InterruptedException {
        if (timeout.isNegative()) {
            return false;
        }
        final long deadlineMillis = System.currentTimeMillis() + timeout.toMillis();
        while (true) {
            if (tryLock()) {
                return true;
            }
            final long remainingMillis = deadlineMillis - System.currentTimeMillis();
            if (remainingMillis <= 0) {
                return false;
            }
            if (Thread.interrupted()) {
                throw new InterruptedException();
            }
            wait(remainingMillis);
        }
    }

    @Override
    public synchronized boolean releaseLock() {
        if (!locked) {
            return true;
        }
        locked = false;
        log.debug("lock [{}] released by thread [{}]", lockName, Thread.currentThread().getName());
        notifyAll();
        return true;
    }

    @Override
    public synchronized boolean isLockedByCurrentThread() {
        return locked && ownerThreadId == Thread.currentThread().getId();
    }

    @Override
    public synchronized boolean isLocked() {
        return locked;
    }

    public synchronized boolean isReleased() {
        return !locked;
    }

    public synchronized long getLastLockedAt() {
        return lastLockedAt;
    }

    @Override
    public LockMode getLockMode() {
        return LockMode.BLOCKING;
    }
}