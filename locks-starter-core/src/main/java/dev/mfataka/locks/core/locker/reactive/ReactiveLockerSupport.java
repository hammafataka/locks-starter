package dev.mfataka.locks.core.locker.reactive;

import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.reactivestreams.Publisher;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.retry.Repeat;
import reactor.util.context.Context;

import lombok.RequiredArgsConstructor;

import dev.mfataka.locks.api.base.BaseLocker;
import dev.mfataka.locks.api.base.ReactiveBaseLocker;
import dev.mfataka.locks.api.exception.LockAcquisitionException;
import dev.mfataka.locks.api.utils.LockLog;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 21.03.2023 11:49
 */
@RequiredArgsConstructor
public abstract class ReactiveLockerSupport implements ReactiveBaseLocker {
    private static final LockLog log = LockLog.of(ReactiveLockerSupport.class);

    protected final String lockName;

    @Override
    public <T> Mono<T> tryLock(@NotNull Supplier<Mono<T>> criticalSection, @NotNull Supplier<Mono<T>> fallback) {
        return executeMono(null, criticalSection, fallback);
    }

    @Override
    public <T> Mono<T> tryLock(@NotNull Supplier<Mono<T>> criticalSection) {
        return executeMono(null, criticalSection, monoFallback());
    }

    @Override
    public <T> Mono<T> obtainLock(@NotNull Duration timeout, @NotNull Supplier<Mono<T>> criticalSection, @NotNull Supplier<Mono<T>> fallback) {
        return executeMono(timeout, criticalSection, fallback);
    }

    @Override
    public <T> Mono<T> obtainLock(@NotNull Duration timeout,
                                  @NotNull Supplier<Mono<T>> criticalSection) {
        return executeMono(timeout, criticalSection, monoFallback());
    }

    @Override
    public <T> Flux<T> tryLockMany(@NotNull Supplier<Flux<T>> criticalSection,
                                   @NotNull Supplier<Flux<T>> fallback) {
        return executeFlux(null, criticalSection, fallback);
    }

    @Override
    public <T> Flux<T> tryLockMany(@NotNull Supplier<Flux<T>> criticalSection) {
        return executeFlux(null, criticalSection, fluxFallback());
    }

    @Override
    public <T> Flux<T> obtainLockMany(@NotNull Duration timeout, @NotNull Supplier<Flux<T>> criticalSection, @NotNull Supplier<Flux<T>> fallback) {
        return executeFlux(timeout, criticalSection, fallback);
    }

    @Override
    public <T> Flux<T> obtainLockMany(@NotNull Duration timeout, @NotNull Supplier<Flux<T>> criticalSection) {
        return executeFlux(timeout, criticalSection, fluxFallback());
    }


    private <T> Mono<T> executeMono(@Nullable Duration timeout,
                                    Supplier<Mono<T>> criticalSection,
                                    Supplier<Mono<T>> fallback) {
        return Mono.usingWhen(
                onSupplier(),
                baseLock -> acquireLock(timeout, baseLock)
                        .flatMap(locked -> locked
                                ? Mono.defer(criticalSection)
                                : Mono.defer(fallback)),
                onAsyncComplete(),
                onAsyncError(),
                onAsyncCancel()
        ).contextWrite(this::onContextWrite);
    }

    private <T> Flux<T> executeFlux(@Nullable Duration timeout,
                                    Supplier<Flux<T>> criticalSection,
                                    Supplier<Flux<T>> fallback) {
        return Flux.usingWhen(
                onSupplier(),
                baseLock -> acquireLock(timeout, baseLock)
                        .flatMapMany(locked -> locked
                                ? Flux.defer(criticalSection)
                                : Flux.defer(fallback)),
                onAsyncComplete(),
                onAsyncError(),
                onAsyncCancel()
        ).contextWrite(this::onContextWrite);
    }


    @NotNull
    private Mono<Boolean> acquireLock(@Nullable final Duration timeout, final BaseLocker baseLock) {
        if (Objects.nonNull(timeout) && !timeout.isNegative()) {
            return obtain(baseLock)
                    .filter(result -> result)
                    .repeatWhenEmpty(Repeat.onlyIf(ctx -> true)
                            .timeout(timeout)
                            .fixedBackoff(Duration.ofMillis(100))
                            .doOnRepeat(ctx -> log.debugIfEnabled(
                                    LockLog.repeatDebugMessageLog, ctx)))
                    .defaultIfEmpty(false)
                    .doOnNext(result -> log.debugIfEnabled(
                            LockLog.durationDebugMessageLog, lockName, timeout));
        }
        return obtain(baseLock)
                .filter(result -> result)
                .defaultIfEmpty(false)
                .doOnNext(lockResult -> {
                    log.debugIfEnabled(LockLog.graceFullLockMessage, lockName);
                    log.info(LockLog.lockMessageLog, lockResult);
                });
    }


    private <T> Supplier<Mono<T>> monoFallback() {
        return () -> Mono.error(new LockAcquisitionException(
                "Failed to acquire lock [" + lockName + "]"));
    }

    private <T> Supplier<Flux<T>> fluxFallback() {
        return () -> Flux.error(new LockAcquisitionException(
                "Failed to acquire lock [" + lockName + "]"));
    }


    private Context onContextWrite(Context context) {
        return context.put("REACTIVE_LOCK_CONTEXT_ID",
                "REACTIVE_LOCK_CONTEXT:" + UUID.randomUUID());
    }

    protected abstract BaseLocker getBaseLock();

    @NotNull
    private Mono<BaseLocker> onSupplier() {
        return Mono.just(this.getBaseLock());
    }

    private Mono<Boolean> obtain(final BaseLocker baseLock) {
        return Mono.fromSupplier(baseLock::tryLock);
    }

    private Mono<Boolean> release(final BaseLocker baseLock) {
        return Mono.fromSupplier(baseLock::releaseLock);
    }

    @NotNull
    private Function<BaseLocker, Publisher<?>> onAsyncComplete() {
        return baseLock -> release(baseLock)
                .doOnNext(releaseResult -> {
                    log.debugIfEnabled(LockLog.releaseDebugMessageLog, lockName, releaseResult);
                    log.trace(LockLog.releaseInfoMessageLog, releaseResult);
                });
    }

    @NotNull
    private BiFunction<BaseLocker, Throwable, Publisher<?>> onAsyncError() {
        return (baseLock, err) -> release(baseLock)
                .doOnNext(releaseResult -> {
                    log.debugIfEnabled(LockLog.errorDebugMessageLog, lockName, err.getMessage(), err);
                    log.info(LockLog.errorInfoMessageLog, releaseResult);
                });
    }

    @NotNull
    private Function<BaseLocker, Publisher<?>> onAsyncCancel() {
        return baseLock -> release(baseLock)
                .doOnNext(releaseResult -> {
                    log.debugIfEnabled(LockLog.asyncDebugLog, lockName);
                    log.info(LockLog.asyncCancelReleaseLog, releaseResult);
                });
    }
}