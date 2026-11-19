package dev.mfataka.locks.core.strategy;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.jetbrains.annotations.NotNull;
import org.reactivestreams.Publisher;

import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import dev.mfataka.locks.api.base.BaseLocker;
import dev.mfataka.locks.api.base.ReactiveBaseLocker;
import dev.mfataka.locks.api.exception.LockAcquisitionException;
import dev.mfataka.locks.api.exception.LockOperationException;
import dev.mfataka.locks.core.descriptor.LockDescriptor;
import dev.mfataka.locks.core.factory.DistributedLockRegistry;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 14.04.2025 17:55
 */
public abstract class UnifiedStrategySupport {

    /**
     * The distributed lock registry, or {@code null} when database-backed / distributed locks are
     * disabled ({@code locks.starter.distributed-enabled=false}). Local (JVM) locking never touches it.
     */
    private final DistributedLockRegistry distributedLockRegistry;

    protected UnifiedStrategySupport(final DistributedLockRegistry distributedLockRegistry) {
        this.distributedLockRegistry = distributedLockRegistry;
    }

    /**
     * @return the distributed lock registry
     * @throws IllegalStateException if distributed locks are disabled, so that using
     *                               {@code @DistributedLocked} / {@code @ReactiveDistributedLocked}
     *                               fails fast with an actionable message instead of an NPE
     */
    protected DistributedLockRegistry requireDistributedRegistry() {
        if (distributedLockRegistry == null) {
            throw new IllegalStateException("Database-backed / distributed locks are disabled "
                    + "(locks.starter.distributed-enabled=false). Set it to true and provide a DataSource "
                    + "to use @DistributedLocked / @ReactiveDistributedLocked.");
        }
        return distributedLockRegistry;
    }

    protected static Object executeCriticalSection(final ProceedingJoinPoint joinPoint, final LockDescriptor lockDescriptor, final BaseLocker locker) throws LockOperationException {
        final var lockName = lockDescriptor.name();
        try {
            final var waitTime = lockDescriptor.getTimeout();
            if (!waitTime.isZero() && !waitTime.isNegative()) {
                final var locked = locker.obtainLock(waitTime);
                if (locked) {
                    final var executed = executeJoinPoint(joinPoint);
                    locker.releaseLock();
                    return executed;
                }
                throw new LockAcquisitionException(lockName, "Could not obtain lock: " + lockName);
            }

            final var locked = locker.tryLock();
            if (locked) {
                final var executed = executeJoinPoint(joinPoint);
                locker.releaseLock();
                return executed;
            }
            throw new LockAcquisitionException(lockName, "Could not obtain lock: " + lockName);
        } catch (Exception e) {
            if (e instanceof LockOperationException) {
                throw (LockOperationException) e;
            }
            throw new LockOperationException(lockName, e);
        }
    }

    private static Object executeJoinPoint(final ProceedingJoinPoint joinPoint) throws LockOperationException {
        try {
            return joinPoint.proceed();
        } catch (Throwable e) {
            throw new LockOperationException(e);
        }
    }

    @SuppressWarnings("unchecked")
    protected @NotNull Publisher<?> getCorePublisher(final ProceedingJoinPoint joinPoint, final LockDescriptor lockDescriptor, final ReactiveBaseLocker lock) {
        try {
            final var signature = (MethodSignature) joinPoint.getSignature();
            final var returnType = signature.getReturnType();

            final var evaluatedName = lockDescriptor.name();
            final var timeout = lockDescriptor.getTimeout();

            if (Mono.class.isAssignableFrom(returnType)) {
                if (timeout.isZero()) {
                    return lock.tryLock(
                            () -> (Mono<Object>) executeJoinPoint(joinPoint),
                            () -> Mono.error(new LockAcquisitionException(
                                    "Reactive lock not acquired: " + evaluatedName))
                    );
                }
                return lock.obtainLock(
                        timeout,
                        () -> (Mono<Object>) executeJoinPoint(joinPoint),
                        () -> Mono.error(new LockAcquisitionException(
                                "Reactive lock not acquired: " + evaluatedName))
                );
            } else if (Flux.class.isAssignableFrom(returnType)) {
                if (timeout.isZero()) {
                    return lock.tryLockMany(
                            () -> (Flux<Object>) executeJoinPoint(joinPoint),
                            () -> Flux.error(new LockAcquisitionException(
                                    "Reactive lock not acquired: " + evaluatedName))
                    );
                }
                return lock.obtainLockMany(
                        timeout,
                        () -> (Flux<Object>) executeJoinPoint(joinPoint),
                        () -> Flux.error(new LockAcquisitionException(
                                "Reactive lock not acquired: " + evaluatedName))
                );
            }
            throw new LockOperationException("@ReactiveLocked must be applied to Mono<T> or Flux<T> methods");
        } catch (Exception e) {
            if (e instanceof LockOperationException) {
                return Mono.error(e);
            }
            return Mono.error(new LockOperationException(lock.getLockName(), e));
        }
    }
}