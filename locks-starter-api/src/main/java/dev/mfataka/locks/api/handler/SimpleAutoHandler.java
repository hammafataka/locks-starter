package dev.mfataka.locks.api.handler;

import static java.util.Objects.requireNonNull;

import java.time.Duration;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import javax.annotation.concurrent.ThreadSafe;

import org.jetbrains.annotations.Blocking;
import org.jetbrains.annotations.Nullable;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

import dev.mfataka.locks.api.base.AutoHandler;
import dev.mfataka.locks.api.base.BaseLocker;
import dev.mfataka.locks.api.exception.LockAcquisitionException;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 27.03.2023 22:26
 */
@Blocking
@ThreadSafe
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public final class SimpleAutoHandler<T> implements AutoHandler<T> {

    private final BaseLocker lock;

    private final Runnable runnable;
    private final Runnable mapSideEffects;
    private final Supplier<? extends T> mapper;

    private final Predicate<? super Throwable> mapPredicate;
    private final Function<? super Throwable, ? extends Throwable> errorMapper;

    private final Predicate<? super Throwable> fbPredicate;
    private final Function<? super Throwable, ? extends T> fallback;

    private final Predicate<? super Throwable> onErrorPredicate;
    private final Consumer<? super Throwable> onErrorConsumer;

    public static <X> SimpleAutoHandler<X> of(final BaseLocker lock) {
        requireNonNull(lock, "lock");
        return new SimpleAutoHandler<>(lock, null, null, null, null, null, null, null, null, null);
    }

    @Override
    public AutoHandler<Void> accept(final Runnable criticalSection) {
        requireNonNull(criticalSection, "criticalSection");

        final Runnable newSideEffects;
        if (this.mapSideEffects == null && this.mapper == null) {
            newSideEffects = null;
        } else {
            newSideEffects = () -> {
                if (this.mapSideEffects != null) this.mapSideEffects.run();
                if (this.mapper != null) this.mapper.get();
            };
        }

        final Runnable combined;
        if (this.runnable == null && newSideEffects == null) {
            combined = criticalSection;
        } else {
            combined = () -> {
                if (newSideEffects != null) newSideEffects.run();
                if (this.runnable != null) this.runnable.run();
                criticalSection.run();
            };
        }

        return new SimpleAutoHandler<>(
                lock,
                combined,
                null,
                null,
                mapPredicate,
                errorMapper,
                fbPredicate,
                null,
                onErrorPredicate,
                onErrorConsumer
        );
    }

    @Override
    public <R> AutoHandler<R> map(final Supplier<R> criticalSection) {
        requireNonNull(criticalSection, "criticalSection");

        // Fold existing mapper into side effects
        final Runnable newSideEffects;
        if (this.mapSideEffects == null && this.mapper == null) {
            newSideEffects = null;
        } else {
            newSideEffects = () -> {
                if (this.mapSideEffects != null) this.mapSideEffects.run();
                if (this.mapper != null) this.mapper.get();
            };
        }

        return new SimpleAutoHandler<>(
                lock,
                this.runnable,
                newSideEffects,
                criticalSection,
                mapPredicate,
                errorMapper,
                null,
                null,
                onErrorPredicate,
                onErrorConsumer
        );
    }

    @Override
    public AutoHandler<T> onErrorMap(final Predicate<? super Throwable> predicate, final Function<? super Throwable, ? extends Throwable> mapperFn) {
        requireNonNull(predicate, "predicate");
        requireNonNull(mapperFn, "mapper");
        return new SimpleAutoHandler<>(lock, runnable, mapSideEffects, mapper, predicate, mapperFn, fbPredicate, fallback, onErrorPredicate, onErrorConsumer);
    }

    @Override
    public AutoHandler<T> onErrorResume(final Function<? super Throwable, T> fallback) {
        return onErrorResume(t -> true, fallback);
    }

    @Override
    public AutoHandler<T> onErrorResume(final Predicate<? super Throwable> predicate,
                                        final Function<? super Throwable, T> fb) {
        requireNonNull(predicate, "predicate");
        requireNonNull(fb, "fallback");
        return onErrorReturn(predicate, fb);
    }

    @Override
    public AutoHandler<T> doOnError(final Consumer<? super Throwable> consumer) {
        return doOnError(t -> true, consumer);
    }

    @Override
    public AutoHandler<T> doOnError(final Predicate<? super Throwable> predicate,
                                    final Consumer<? super Throwable> consumer) {
        requireNonNull(predicate, "predicate");
        requireNonNull(consumer, "consumer");
        return new SimpleAutoHandler<>(lock, runnable, mapSideEffects, mapper, mapPredicate, errorMapper, fbPredicate, fallback, predicate, consumer);
    }

    @Override
    public AutoHandler<T> onErrorReturn(final T fallbackValue) {
        return onErrorReturn(t -> true, t -> fallbackValue);
    }

    @Override
    public AutoHandler<T> onErrorReturn(final Predicate<? super Throwable> predicate,
                                        final Function<? super Throwable, ? extends T> fb) {
        requireNonNull(predicate, "predicate");
        requireNonNull(fb, "fallback");
        return new SimpleAutoHandler<>(lock, runnable, mapSideEffects, mapper, mapPredicate, errorMapper, predicate, fb, onErrorPredicate, onErrorConsumer);
    }

    @Override
    public T get() {
        return executeTryLock(null);
    }

    @Override
    public T get(final Duration timeout) throws InterruptedException {
        requireNonNull(timeout, "timeout");
        return executeObtainLock(timeout, null);
    }

    @Override
    public T getOrElse(final Supplier<T> fallback) {
        requireNonNull(fallback, "fallback");
        return executeTryLock(fallback);
    }

    @Override
    public T getOrElse(final Duration timeout, final Supplier<T> fallback) throws InterruptedException {
        requireNonNull(timeout, "timeout");
        requireNonNull(fallback, "fallback");
        return executeObtainLock(timeout, fallback);
    }

    @Override
    public void getOrNothing(Runnable fallback) {
        requireNonNull(fallback, "fallback");
        executeTryLock(() -> {
            fallback.run();
            return null;
        });
    }

    @Override
    public void getOrNothing(Duration timeout, Runnable fallback) throws InterruptedException {
        requireNonNull(timeout, "timeout");
        requireNonNull(fallback, "fallback");
        executeObtainLock(timeout, () -> {
            fallback.run();
            return null;
        });
    }


    private T executeTryLock(@Nullable final Supplier<T> fallback) {
        boolean acquired = false;
        try {
            acquired = lock.tryLock();
            if (!acquired) {
                if (fallback != null) {
                    return fallback.get();
                }
                throw new LockAcquisitionException("Failed to acquire lock [" + lock.getLockName() + "]");
            }
            if (runnable != null) runnable.run();
            if (mapper != null) return mapper.get();
            return null;
        } catch (LockAcquisitionException lae) {
            throw lae;
        } catch (Throwable t) {
            notifyErrorConsumer(t);
            return handleThrowable(t);
        } finally {
            if (acquired) {
                lock.releaseLock();
            }
        }
    }

    private T executeObtainLock(final Duration timeout, @Nullable final Supplier<T> fallback) throws InterruptedException {
        boolean acquired = false;
        try {
            acquired = lock.obtainLock(timeout);
            return executeReturn(acquired, fallback);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw ie;
        } catch (Throwable t) {
            notifyErrorConsumer(t);
            return handleThrowable(t);
        } finally {
            if (acquired) {
                lock.releaseLock();
            }
        }
    }

    private T executeReturn(final boolean acquired, @Nullable final Supplier<T> fallback) {
        if (!acquired) {
            if (fallback != null) return fallback.get();
            throw new LockAcquisitionException("Failed to acquire lock [" + lock.getLockName() + "]");
        }
        if (mapSideEffects != null) mapSideEffects.run();
        if (runnable != null) runnable.run();
        if (mapper != null) return mapper.get();
        return null;
    }

    private void notifyErrorConsumer(final Throwable t) {
        if (onErrorConsumer != null && (onErrorPredicate == null || onErrorPredicate.test(t))) {
            try {
                onErrorConsumer.accept(t);
            } catch (Throwable ignored) {
            }
        }
    }

    private T handleThrowable(Throwable t) {
        if (mapPredicate != null && errorMapper != null && mapPredicate.test(t)) {
            return rethrow(errorMapper.apply(t));
        }
        if (fbPredicate != null && fallback != null && fbPredicate.test(t)) {
            return fallback.apply(t);
        }
        return rethrow(t);
    }

    private static <X> X rethrow(Throwable t) {
        if (t instanceof RuntimeException re) throw re;
        throw new RuntimeException(t);
    }
}