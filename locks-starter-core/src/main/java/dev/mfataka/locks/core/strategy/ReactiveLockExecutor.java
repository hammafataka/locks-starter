package dev.mfataka.locks.core.strategy;

import org.aspectj.lang.ProceedingJoinPoint;

import dev.mfataka.locks.core.descriptor.LockDescriptor;
import dev.mfataka.locks.core.factory.DistributedLockRegistry;
import dev.mfataka.locks.core.factory.LockRegistry;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 14.04.2025 17:40
 */
public class ReactiveLockExecutor extends UnifiedStrategySupport {

    public ReactiveLockExecutor(final DistributedLockRegistry distributedLockRegistry) {
        super(distributedLockRegistry);
    }

    public Object execute(ProceedingJoinPoint pjp, LockDescriptor descriptor) {
        final var lock = switch (descriptor.lockMode()) {
            case REACTIVE -> {
                if (descriptor.lockType().isDistributed()) {
                    yield requireDistributedRegistry().createReactiveDistributedLocker(descriptor.name());
                }
                yield LockRegistry.createReactiveLocker(descriptor.name());
            }
            case BLOCKING -> throw new IllegalStateException("FATAL: Lock mode must not be Blocking");
        };
        return getCorePublisher(pjp, descriptor, lock);

    }
}
