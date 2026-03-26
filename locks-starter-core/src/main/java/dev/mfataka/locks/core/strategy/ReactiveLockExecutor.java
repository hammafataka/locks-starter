package dev.mfataka.locks.core.strategy;

import org.aspectj.lang.ProceedingJoinPoint;

import lombok.RequiredArgsConstructor;

import dev.mfataka.locks.core.descriptor.LockDescriptor;
import dev.mfataka.locks.core.factory.DistributedLockRegistry;
import dev.mfataka.locks.core.factory.LockRegistry;

/**
 * @author HAMMA FATAKA
 */
@RequiredArgsConstructor
public class ReactiveLockExecutor extends UnifiedStrategySupport {
    private final DistributedLockRegistry distributedLockRegistry;


    public Object execute(ProceedingJoinPoint pjp, LockDescriptor descriptor) {
        final var lock = switch (descriptor.lockMode()) {
            case REACTIVE -> {
                if (descriptor.lockType().isDistributed()) {
                    yield distributedLockRegistry.createReactiveDistributedLocker(descriptor.name());
                }
                yield LockRegistry.createReactiveLocker(descriptor.name());
            }
            case BLOCKING -> throw new IllegalStateException("FATAL: Lock mode must not be Blocking");
        };
        return getCorePublisher(pjp, descriptor, lock);

    }
}
