package dev.mfataka.locks.api.base;

import java.time.Duration;
import java.util.function.Supplier;

import dev.mfataka.locks.api.Locker;

/**
 * Base interface for all blocking lock implementations (simple, distributed).
 *
 * <p>Provides both low-level lock primitives ({@link #tryLock()}, {@link #obtainLock(Duration)},
 * {@link #releaseLock()}) and high-level convenience methods ({@link #accept(Runnable)},
 * {@link #map(Supplier)}, {@link #handler()}) that delegate to {@link AutoHandler} for
 * automatic lock management.
 *
 * <h3>Recommended usage — AutoHandler shortcuts:</h3>
 * <pre>{@code
 * SimpleLocker locker = LockRegistry.simpleLock().get("my-lock");
 *
 * // Run an action under the lock
 * locker.accept(() -> doCriticalWork()).get();
 *
 * // Run and return a result
 * String result = locker.map(() -> computeResult()).get();
 *
 * // With fallback if lock not acquired
 * String result = locker.map(() -> computeResult())
 *         .getOrElse(() -> cachedResult());
 *
 * // With timeout
 * String result = locker.map(() -> computeResult())
 *         .get(Duration.ofSeconds(10));
 * }</pre>
 *
 * <h3>Low-level usage — manual try-finally:</h3>
 * <pre>{@code
 * if (locker.tryLock()) {
 *     try {
 *         // critical section
 *     } finally {
 *         locker.releaseLock();
 *     }
 * }
 * }</pre>
 *
 * <p>Prefer the {@link AutoHandler} shortcuts over manual try-finally. They eliminate
 * boilerplate, guarantee release, and enforce explicit lock-failure handling.
 *
 * @author HAMMA FATAKA
 * @see AutoHandler
 * @see ReactiveBaseLocker for the non-blocking reactive equivalent
 */
public interface BaseLocker extends Locker {

    /**
     * Creates an {@link AutoHandler} and sets the given supplier as the critical section.
     *
     * <p>Shorthand for {@code handler().map(criticalSection)}. The supplier only executes
     * if the lock is acquired. Complete the chain with a terminal call ({@link AutoHandler#get()},
     * {@link AutoHandler#getOrElse(Supplier)}).
     *
     * <pre>{@code
     * String result = locker.map(() -> computeResult()).get();
     *
     * // With error handling
     * String result = locker.map(() -> riskyOperation())
     *         .onErrorReturn("default")
     *         .getOrElse(() -> "lock unavailable");
     * }</pre>
     *
     * @param criticalSection the supplier to execute while the lock is held
     * @param <T>             the return type
     * @return an {@link AutoHandler} ready for terminal invocation or further chaining
     */
    @SuppressWarnings("unchecked")
    default <T> AutoHandler<T> map(final Supplier<T> criticalSection) {
        final var handler = (AutoHandler<T>) handler();
        return handler.map(criticalSection);
    }

    /**
     * Creates an {@link AutoHandler} and sets the given runnable as the critical section.
     *
     * <p>Shorthand for {@code handler().accept(criticalSection)}. The runnable only executes
     * if the lock is acquired. Returns {@code AutoHandler<Void>} since the runnable produces
     * no value.
     *
     * <pre>{@code
     * locker.accept(() -> saveToDatabase()).get();
     *
     * // With fallback
     * locker.accept(() -> saveToDatabase())
     *       .getOrElse(() -> {
     *           log.warn("could not acquire lock");
     *           return null;
     *       });
     * }</pre>
     *
     * @param criticalSection the action to execute while the lock is held
     * @return an {@link AutoHandler} ready for terminal invocation or further chaining
     */
    default AutoHandler<Void> accept(final Runnable criticalSection) {
        return handler().accept(criticalSection);
    }

    /**
     * Creates a bare {@link AutoHandler} bound to this lock.
     *
     * <p>Use this when you need to configure error handlers before setting the critical section,
     * or when chaining multiple {@code accept}/{@code map} calls.
     *
     * <pre>{@code
     * // Configure error handling first, then set critical section
     * String result = locker.handler()
     *         .doOnError(e -> log.error("failed", e))
     *         .map(() -> computeResult())
     *         .onErrorReturn("default")
     *         .get();
     * }</pre>
     *
     * @param <T> the result type
     * @return a new {@link AutoHandler} bound to this lock
     */
    default <T> AutoHandler<T> handler() {
        return AutoHandler.of(this);
    }

    /**
     * Attempts to acquire the lock without waiting.
     *
     * <p>Returns immediately with the result. If the lock is already held by another thread,
     * returns {@code false}. The caller is responsible for calling {@link #releaseLock()} after
     * the critical section completes.
     *
     * <p>Prefer {@link #map(Supplier)} or {@link #accept(Runnable)} over direct use of this method.
     *
     * @return {@code true} if the lock was acquired, {@code false} otherwise
     */
    boolean tryLock();

    /**
     * Attempts to acquire the lock, retrying until the timeout expires.
     *
     * <p>If the lock cannot be acquired within the given duration, returns {@code false}.
     * The caller is responsible for calling {@link #releaseLock()} after the critical section.
     *
     * <p>Prefer {@link AutoHandler#get(Duration)} or {@link AutoHandler#getOrElse(Duration, Supplier)}
     * over direct use of this method.
     *
     * @param timeout maximum time to wait for the lock; must be non-negative
     * @return {@code true} if the lock was acquired, {@code false} if the timeout expired
     * @throws InterruptedException if the current thread is interrupted while waiting
     */
    boolean obtainLock(final Duration timeout) throws InterruptedException;

    /**
     * Releases the lock.
     *
     * <p>If the lock is not currently held, returns {@code true} (idempotent).
     * Some implementations (e.g. {@code SimpleLocker}) require the lock to be released
     * by the same thread that acquired it.
     *
     * @return {@code true} if the lock was released or was already released,
     * {@code false} if the lock could not be released (e.g. held by another thread)
     */
    boolean releaseLock();

    /**
     * Checks whether the current thread holds this lock.
     *
     * @return {@code true} if the current thread holds this lock
     */
    boolean isLockedByCurrentThread();

    /**
     * Checks whether this lock is currently held by any thread.
     *
     * @return {@code true} if the lock is held
     */
    boolean isLocked();

    /**
     * Checks whether this lock is currently released (not held by any thread).
     *
     * <p>Equivalent to {@code !isLocked()}.
     *
     * @return {@code true} if the lock is not held
     */
    boolean isReleased();
}