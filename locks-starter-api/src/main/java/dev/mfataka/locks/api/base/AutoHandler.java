package dev.mfataka.locks.api.base;

import java.time.Duration;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.jetbrains.annotations.Blocking;

import dev.mfataka.locks.api.exception.LockAcquisitionException;
import dev.mfataka.locks.api.handler.SimpleAutoHandler;

/**
 * A fluent, blocking handler for executing code under a lock with automatic acquisition and release.
 *
 * <p>{@code AutoHandler} eliminates manual try-finally lock management. It acquires the lock,
 * runs your critical section, and releases the lock automatically. If the lock cannot be acquired,
 * it either throws {@link LockAcquisitionException} or invokes a fallback you provide.
 *
 * <h3>Two concerns, fully separated:</h3>
 * <ul>
 *   <li><b>Lock not acquired</b> — handled by {@link #getOrElse} (fallback) or {@link #get} (throws)</li>
 *   <li><b>Critical section threw</b> — handled by {@link #doOnError}, {@link #onErrorResume},
 *       {@link #onErrorReturn}, {@link #onErrorMap}</li>
 * </ul>
 *
 * <p>{@link LockAcquisitionException} always bypasses the error handling chain ({@code doOnError},
 * {@code onErrorResume}, etc.). Use {@link #getOrElse} to handle lock failure gracefully.
 *
 * <h3>Basic usage:</h3>
 * <pre>{@code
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
 * // With error handling for critical section failures
 * String result = locker.map(() -> riskyOperation())
 *         .doOnError(e -> log.error("failed", e))
 *         .onErrorResume(e -> fallbackValue(e))
 *         .getOrElse(() -> "lock unavailable");
 * }</pre>
 *
 * <h3>Chaining rules:</h3>
 * <ul>
 *   <li>{@code accept} → {@code map}: runnable runs first, then supplier returns value</li>
 *   <li>{@code map} → {@code accept}: previous map becomes side effect, accept runs after</li>
 *   <li>{@code map} → {@code map}: previous map becomes side effect, last map returns value</li>
 *   <li>Error handlers can be set at any point in the chain before a terminal call</li>
 * </ul>
 *
 * @param <T> the type of value returned by the critical section
 * @author HAMMA FATAKA
 * @apiNote The default implementation {@link SimpleAutoHandler} is thread-safe.
 * <p/>
 * For the non-blocking equivalent use {@link ReactiveBaseLocker}
 * @see BaseLocker#handler()
 * @see BaseLocker#accept(Runnable)
 * @see BaseLocker#map(Supplier)
 */
@Blocking
public interface AutoHandler<T> {

    /**
     * Creates a new {@code AutoHandler} bound to the given lock.
     *
     * <p>Prefer using {@link BaseLocker#accept(Runnable)}, {@link BaseLocker#map(Supplier)},
     * or {@link BaseLocker#handler()} directly on the locker instance instead of calling this
     * method explicitly.
     *
     * @param baseLock the lock to acquire and release automatically
     * @param <T>      the result type
     * @return a new handler bound to the lock
     * @throws NullPointerException if {@code baseLock} is null
     */
    static <T> AutoHandler<T> of(final BaseLocker baseLock) {
        return SimpleAutoHandler.of(baseLock);
    }

    // ==================== Critical Section ====================

    /**
     * Sets a {@link Runnable} as the critical section to execute under the lock.
     *
     * <p>Returns an {@code AutoHandler<Void>} since the runnable produces no return value.
     * If a previous {@link #map(Supplier)} was chained, it becomes a side effect that runs
     * before this runnable.
     *
     * <pre>{@code
     * locker.accept(() -> saveToDatabase()).get();
     * }</pre>
     *
     * @param criticalSection the action to execute while the lock is held
     * @return a new handler with the runnable set
     * @throws NullPointerException if {@code criticalSection} is null
     */
    AutoHandler<Void> accept(final Runnable criticalSection);

    /**
     * Sets a {@link Supplier} as the critical section to execute under the lock.
     *
     * <p>The supplier's return value becomes the result of the terminal call ({@link #get},
     * {@link #getOrElse}). If a previous {@code map} or {@code accept} was chained, it
     * becomes a side effect that runs before this supplier.
     *
     * <pre>{@code
     * String result = locker.map(() -> computeResult()).get();
     * }</pre>
     *
     * @param criticalSection the supplier to execute while the lock is held
     * @param <R>             the return type of the supplier
     * @return a new handler with the supplier set
     * @throws NullPointerException if {@code criticalSection} is null
     */
    <R> AutoHandler<R> map(final Supplier<R> criticalSection);

    // ==================== Error Handling ====================
    // These handlers apply ONLY to exceptions thrown during the critical section.
    // LockAcquisitionException (lock not acquired) always bypasses these handlers.

    /**
     * Transforms any exception thrown by the critical section into a different exception.
     *
     * <p>The transformed exception is then rethrown. This does not recover from the error —
     * use {@link #onErrorResume} or {@link #onErrorReturn} for recovery.
     *
     * <pre>{@code
     * locker.map(() -> riskyCall())
     *       .onErrorMap(e -> new AppException("wrapped", e))
     *       .get();
     * }</pre>
     *
     * @param mapper function that transforms the original exception
     * @return a new handler with the error mapper set
     */
    default AutoHandler<T> onErrorMap(Function<? super Throwable, ? extends Throwable> mapper) {
        return onErrorMap(t -> true, mapper);
    }

    /**
     * Transforms exceptions of a specific type thrown by the critical section.
     *
     * <p>Only exceptions matching the given class are transformed; others propagate unchanged.
     *
     * <pre>{@code
     * locker.map(() -> riskyCall())
     *       .onErrorMap(IOException.class, e -> new AppException("IO failed", e))
     *       .get();
     * }</pre>
     *
     * @param type   the exception class to match
     * @param mapper function that transforms the matched exception
     * @param <E>    the exception type
     * @return a new handler with the error mapper set
     */
    default <E> AutoHandler<T> onErrorMap(final Class<E> type, Function<? super Throwable, ? extends Throwable> mapper) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(mapper, "mapper");
        return onErrorMap(type::isInstance, mapper);
    }

    /**
     * Transforms exceptions matching the predicate thrown by the critical section.
     *
     * <p>Non-matching exceptions propagate unchanged.
     *
     * @param predicate test to determine if the exception should be transformed
     * @param mapper    function that transforms the matched exception
     * @return a new handler with the error mapper set
     */
    AutoHandler<T> onErrorMap(Predicate<? super Throwable> predicate, Function<? super Throwable, ? extends Throwable> mapper);

    /**
     * Recovers from any exception thrown by the critical section by computing a fallback value.
     *
     * <p>The exception is swallowed and the computed value is returned instead.
     *
     * <pre>{@code
     * Result result = locker.map(() -> processRun())
     *       .onErrorResume(e -> {
     *           log.error("Processing failed", e);
     *           eventService.logException(e);
     *           return Result.fail("failed: " + e);
     *       })
     *       .get();
     * }</pre>
     *
     * @param fallback function that computes the recovery value from the exception
     * @return a new handler with the error recovery set
     */
    AutoHandler<T> onErrorResume(Function<? super Throwable, T> fallback);

    /**
     * Recovers from exceptions matching the predicate by computing a fallback value.
     *
     * <p>Non-matching exceptions propagate unchanged.
     *
     * @param predicate test to determine if recovery should apply
     * @param fallback  function that computes the recovery value
     * @return a new handler with the conditional error recovery set
     */
    AutoHandler<T> onErrorResume(Predicate<? super Throwable> predicate, Function<? super Throwable, T> fallback);

    /**
     * Performs a side-effect action when any exception is thrown by the critical section.
     *
     * <p>The exception still propagates after the consumer runs. Use this for logging,
     * metrics, or marking records as failed. If the consumer itself throws, that exception
     * is silently swallowed to preserve the original error flow.
     *
     * <p>Since {@code AutoHandler} is blocking, it is safe to perform database operations
     * or other blocking calls inside the consumer.
     *
     * <pre>{@code
     * locker.map(() -> processRun())
     *       .doOnError(e -> {
     *           log.error("Processing failed", e);
     *           auditService.markAsFailed(operatorId, e);
     *       })
     *       .onErrorResume(e -> Result.fail("failed"))
     *       .get();
     * }</pre>
     *
     * @param consumer side-effect action to run on error
     * @return a new handler with the error consumer set
     */
    AutoHandler<T> doOnError(Consumer<? super Throwable> consumer);

    /**
     * Performs a side-effect action when an exception matching the predicate is thrown.
     *
     * <p>Non-matching exceptions skip this consumer entirely.
     *
     * @param predicate test to determine if the consumer should run
     * @param consumer  side-effect action to run on matching error
     * @return a new handler with the conditional error consumer set
     */
    AutoHandler<T> doOnError(Predicate<? super Throwable> predicate, Consumer<? super Throwable> consumer);

    /**
     * Recovers from any exception thrown by the critical section with a static value.
     *
     * <pre>{@code
     * String result = locker.map(() -> riskyCall())
     *       .onErrorReturn("default")
     *       .get();
     * }</pre>
     *
     * @param fallback the static value to return on error
     * @return a new handler with the error fallback set
     */
    AutoHandler<T> onErrorReturn(T fallback);

    /**
     * Recovers from exceptions matching the predicate with a computed value.
     *
     * <p>Non-matching exceptions propagate unchanged.
     *
     * @param predicate test to determine if recovery should apply
     * @param fallback  function that computes the recovery value from the exception
     * @return a new handler with the conditional error fallback set
     */
    AutoHandler<T> onErrorReturn(Predicate<? super Throwable> predicate, Function<? super Throwable, ? extends T> fallback);

    /**
     * Recovers from exceptions of a specific type with a computed value.
     *
     * @param type     the exception class to match
     * @param fallback function that computes the recovery value
     * @param <E>      the exception type
     * @return a new handler with the type-based error fallback set
     */
    default <E> AutoHandler<T> onErrorReturn(Class<E> type, Function<? super Throwable, ? extends T> fallback) {
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(fallback, "fallback");
        return onErrorReturn(type::isInstance, fallback);
    }

    // ==================== Terminal Operations ====================
    // These methods trigger lock acquisition, execution, and release.
    // Each method can only be called once per handler chain.

    /**
     * Acquires the lock with {@code tryLock()} (single attempt), executes the critical section,
     * and releases the lock.
     *
     * @return the result of the critical section, or {@code null} if {@link #accept} was used
     * @throws LockAcquisitionException if the lock cannot be acquired
     * @throws RuntimeException         if the critical section throws and no error handler recovers
     */
    T get();

    /**
     * Retries acquiring the lock for the given duration, executes the critical section,
     * and releases the lock.
     *
     * @param timeout maximum time to wait for the lock
     * @return the result of the critical section
     * @throws LockAcquisitionException if the lock cannot be acquired within the timeout
     * @throws InterruptedException     if the thread is interrupted while waiting
     * @throws NullPointerException     if {@code timeout} is null
     */
    T get(Duration timeout) throws InterruptedException;

    /**
     * Acquires the lock with {@code tryLock()} (single attempt). If acquired, executes the
     * critical section. If not acquired, executes the fallback supplier instead — no exception thrown.
     *
     * <pre>{@code
     * String result = locker.map(() -> fetchFromRemote())
     *       .getOrElse(() -> fetchFromCache());
     * }</pre>
     *
     * @param fallback supplier to execute if the lock cannot be acquired
     * @return the result of the critical section or the fallback
     * @throws NullPointerException if {@code fallback} is null
     */
    T getOrElse(Supplier<T> fallback);

    /**
     * Retries acquiring the lock for the given duration. If acquired, executes the critical
     * section. If not acquired within the timeout, executes the fallback supplier instead —
     * no exception thrown.
     *
     * <pre>{@code
     * String result = locker.map(() -> fetchFromRemote())
     *       .getOrElse(Duration.ofSeconds(5), () -> fetchFromCache());
     * }</pre>
     *
     * @param timeout  maximum time to wait for the lock
     * @param fallback supplier to execute if the lock cannot be acquired within the timeout
     * @return the result of the critical section or the fallback
     * @throws InterruptedException if the thread is interrupted while waiting
     * @throws NullPointerException if {@code timeout} or {@code fallback} is null
     */
    T getOrElse(Duration timeout, Supplier<T> fallback) throws InterruptedException;

    /**
     * Acquires the lock with {@code tryLock()} (single attempt). If acquired, executes the
     * critical section set via {@link #accept(Runnable)}. If not acquired, executes the
     * fallback runnable instead — no exception thrown, no return value.
     *
     * <pre>{@code
     * locker.accept(() -> doCriticalWork())
     *       .getOrNothing(() -> log.warn("lock unavailable"));
     * }</pre>
     *
     * @param fallback runnable to execute if the lock cannot be acquired
     * @throws NullPointerException if {@code fallback} is null
     */
    void getOrNothing(Runnable fallback);

    /**
     * Retries acquiring the lock for the given duration. If acquired, executes the critical
     * section set via {@link #accept(Runnable)}. If not acquired within the timeout, executes
     * the fallback runnable instead — no exception thrown, no return value.
     *
     * <pre>{@code
     * locker.accept(() -> doCriticalWork())
     *       .getOrNothing(Duration.ofSeconds(5), () -> log.warn("lock unavailable"));
     * }</pre>
     *
     * @param timeout  maximum time to wait for the lock
     * @param fallback runnable to execute if the lock cannot be acquired within the timeout
     * @throws InterruptedException if the thread is interrupted while waiting
     * @throws NullPointerException if {@code timeout} or {@code fallback} is null
     */
    void getOrNothing(Duration timeout, Runnable fallback) throws InterruptedException;
}