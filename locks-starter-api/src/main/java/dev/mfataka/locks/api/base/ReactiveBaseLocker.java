package dev.mfataka.locks.api.base;

import java.time.Duration;
import java.util.function.Supplier;

import org.jetbrains.annotations.NotNull;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import dev.mfataka.locks.api.Locker;
import dev.mfataka.locks.api.enums.LockMode;
import dev.mfataka.locks.api.exception.LockAcquisitionException;


/**
 * A non-blocking, reactive lock interface for executing critical sections under a lock.
 *
 * <p>{@code ReactiveBaseLocker} provides a safe, structured API for reactive lock management.
 * The critical section is a {@link Supplier} of {@link Mono} or {@link Flux} — it is only
 * invoked when the lock is successfully acquired. Lock release is handled automatically
 * via {@code Flux.usingWhen} / {@code Mono.usingWhen} in the implementation.
 *
 * <h3>Key design principles:</h3>
 * <ul>
 *   <li><b>No booleans</b> — callers never see a lock result boolean. The critical section
 *       only runs when the lock is held.</li>
 *   <li><b>Mandatory failure handling</b> — every method either accepts an explicit fallback
 *       or throws {@link LockAcquisitionException} when the lock cannot be acquired.</li>
 *   <li><b>Lazy execution</b> — critical sections and fallbacks are {@link Supplier}s, ensuring
 *       nothing executes until the lock outcome is determined.</li>
 * </ul>
 *
 * <h3>Two strategies:</h3>
 * <ul>
 *   <li><b>Try once</b> ({@code tryLock}) — attempts to acquire the lock a single time</li>
 *   <li><b>Retry with timeout</b> ({@code obtainLock}) — retries with fixed backoff until
 *       the timeout expires</li>
 * </ul>
 *
 * <h3>Two failure modes:</h3>
 * <ul>
 *   <li><b>Default</b> (single-arg) — signals {@link LockAcquisitionException} if not acquired</li>
 *   <li><b>With fallback</b> (two-arg) — executes the fallback supplier if not acquired</li>
 * </ul>
 *
 * <h3>Usage examples:</h3>
 * <pre>{@code
 * ReactiveLocker locker = LockRegistry.reactiveLock().get("my-lock");
 *
 * // Try once, throw if not acquired
 * Mono<String> result = locker.tryLock(() -> doWork());
 *
 * // Try once with fallback
 * Mono<String> result = locker.tryLock(
 *         () -> doWork(),
 *         () -> Mono.just("fallback")
 * );
 *
 * // Retry for 10 seconds, throw if not acquired
 * Mono<String> result = locker.obtainLock(
 *         Duration.ofSeconds(10),
 *         () -> doWork()
 * );
 *
 * // Retry for 10 seconds with fallback
 * Mono<String> result = locker.obtainLock(
 *         Duration.ofSeconds(10),
 *         () -> doWork(),
 *         () -> Mono.error(new CustomException("unavailable"))
 * );
 *
 * // Flux variant — stream items under lock
 * Flux<Item> items = locker.obtainLockMany(
 *         Duration.ofSeconds(10),
 *         () -> fetchAllItems(),
 *         () -> Flux.empty()
 * );
 * }</pre>
 *
 * @author HAMMA FATAKA
 * @see AutoHandler for the blocking equivalent
 */
public interface ReactiveBaseLocker extends Locker {

    // ==================== Mono: Try Once ====================

    /**
     * Attempts to acquire the lock once. If acquired, executes the critical section.
     * If not acquired, executes the fallback.
     *
     * <p>Both suppliers are lazy — only one is invoked based on the lock outcome.
     * The lock is released automatically after the returned {@code Mono} completes,
     * errors, or is cancelled.
     *
     * <pre>{@code
     * Mono<String> result = locker.tryLock(
     *         () -> fetchFromRemote(),
     *         () -> Mono.just("cached-value")
     * );
     * }</pre>
     *
     * @param criticalSection supplier executed under the lock; only invoked if lock is acquired
     * @param fallback        supplier executed if the lock cannot be acquired
     * @param <T>             the element type
     * @return a {@code Mono<T>} that completes with the result of either the critical section or the fallback
     */
    <T> Mono<T> tryLock(@NotNull Supplier<Mono<T>> criticalSection,
                        @NotNull Supplier<Mono<T>> fallback);

    /**
     * Attempts to acquire the lock once. If acquired, executes the critical section.
     * If not acquired, signals {@link LockAcquisitionException}.
     *
     * <pre>{@code
     * Mono<String> result = locker.tryLock(() -> fetchFromRemote());
     * }</pre>
     *
     * @param criticalSection supplier executed under the lock; only invoked if lock is acquired
     * @param <T>             the element type
     * @return a {@code Mono<T>} that completes with the result or errors with {@link LockAcquisitionException}
     */
    <T> Mono<T> tryLock(@NotNull Supplier<Mono<T>> criticalSection);

    // ==================== Mono: Retry With Timeout ====================

    /**
     * Retries acquiring the lock with fixed backoff for the given duration. If acquired,
     * executes the critical section. If not acquired within the timeout, executes the fallback.
     *
     * <p>The retry uses 100ms fixed backoff between attempts.
     *
     * <pre>{@code
     * Mono<String> result = locker.obtainLock(
     *         Duration.ofSeconds(10),
     *         () -> fetchFromRemote(),
     *         () -> Mono.error(new CustomException("lock unavailable"))
     * );
     * }</pre>
     *
     * @param timeout         maximum time to wait for the lock; must be non-negative
     * @param criticalSection supplier executed under the lock; only invoked if lock is acquired
     * @param fallback        supplier executed if the lock cannot be acquired within the timeout
     * @param <T>             the element type
     * @return a {@code Mono<T>} that completes with the result of either the critical section or the fallback
     */
    <T> Mono<T> obtainLock(@NotNull Duration timeout,
                           @NotNull Supplier<Mono<T>> criticalSection,
                           @NotNull Supplier<Mono<T>> fallback);

    /**
     * Retries acquiring the lock with fixed backoff for the given duration. If acquired,
     * executes the critical section. If not acquired within the timeout, signals
     * {@link LockAcquisitionException}.
     *
     * <pre>{@code
     * Mono<String> result = locker.obtainLock(
     *         Duration.ofSeconds(10),
     *         () -> fetchFromRemote()
     * );
     * }</pre>
     *
     * @param timeout         maximum time to wait for the lock; must be non-negative
     * @param criticalSection supplier executed under the lock; only invoked if lock is acquired
     * @param <T>             the element type
     * @return a {@code Mono<T>} that completes with the result or errors with {@link LockAcquisitionException}
     */
    <T> Mono<T> obtainLock(@NotNull Duration timeout,
                           @NotNull Supplier<Mono<T>> criticalSection);

    // ==================== Flux: Try Once ====================

    /**
     * Attempts to acquire the lock once. If acquired, executes the critical section
     * returning a stream of items. If not acquired, executes the fallback.
     *
     * <pre>{@code
     * Flux<Item> items = locker.tryLockMany(
     *         () -> fetchAllItems(),
     *         () -> Flux.empty()
     * );
     * }</pre>
     *
     * @param criticalSection supplier executed under the lock; only invoked if lock is acquired
     * @param fallback        supplier executed if the lock cannot be acquired
     * @param <T>             the element type
     * @return a {@code Flux<T>} that emits items from either the critical section or the fallback
     */
    <T> Flux<T> tryLockMany(@NotNull Supplier<Flux<T>> criticalSection,
                            @NotNull Supplier<Flux<T>> fallback);

    /**
     * Attempts to acquire the lock once. If acquired, executes the critical section
     * returning a stream of items. If not acquired, signals {@link LockAcquisitionException}.
     *
     * <pre>{@code
     * Flux<Item> items = locker.tryLockMany(() -> fetchAllItems());
     * }</pre>
     *
     * @param criticalSection supplier executed under the lock; only invoked if lock is acquired
     * @param <T>             the element type
     * @return a {@code Flux<T>} that emits items or errors with {@link LockAcquisitionException}
     */
    <T> Flux<T> tryLockMany(@NotNull Supplier<Flux<T>> criticalSection);

    // ==================== Flux: Retry With Timeout ====================

    /**
     * Retries acquiring the lock with fixed backoff for the given duration. If acquired,
     * executes the critical section returning a stream of items. If not acquired within
     * the timeout, executes the fallback.
     *
     * <pre>{@code
     * Flux<Item> items = locker.obtainLockMany(
     *         Duration.ofSeconds(10),
     *         () -> fetchAllItems(),
     *         () -> Flux.empty()
     * );
     * }</pre>
     *
     * @param timeout         maximum time to wait for the lock; must be non-negative
     * @param criticalSection supplier executed under the lock; only invoked if lock is acquired
     * @param fallback        supplier executed if the lock cannot be acquired within the timeout
     * @param <T>             the element type
     * @return a {@code Flux<T>} that emits items from either the critical section or the fallback
     */
    <T> Flux<T> obtainLockMany(@NotNull Duration timeout,
                               @NotNull Supplier<Flux<T>> criticalSection,
                               @NotNull Supplier<Flux<T>> fallback);

    /**
     * Retries acquiring the lock with fixed backoff for the given duration. If acquired,
     * executes the critical section returning a stream of items. If not acquired within
     * the timeout, signals {@link LockAcquisitionException}.
     *
     * <pre>{@code
     * Flux<Item> items = locker.obtainLockMany(
     *         Duration.ofSeconds(10),
     *         () -> fetchAllItems()
     * );
     * }</pre>
     *
     * @param timeout         maximum time to wait for the lock; must be non-negative
     * @param criticalSection supplier executed under the lock; only invoked if lock is acquired
     * @param <T>             the element type
     * @return a {@code Flux<T>} that emits items or errors with {@link LockAcquisitionException}
     */
    <T> Flux<T> obtainLockMany(@NotNull Duration timeout,
                               @NotNull Supplier<Flux<T>> criticalSection);

    @Override
    default LockMode getLockMode() {
        return LockMode.REACTIVE;
    }
}