package dev.mfataka.locks.core.service;

import java.time.Duration;

import jakarta.annotation.PostConstruct;

import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.PeriodicTrigger;

import lombok.RequiredArgsConstructor;

import dev.mfataka.locks.api.utils.LockLog;
import dev.mfataka.locks.core.config.LocksCorePropertyConfig;
import dev.mfataka.locks.core.descriptor.LockDescriptor;
import dev.mfataka.locks.core.factory.LockRegistry;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 17.04.2025 15:50
 */
@RequiredArgsConstructor
public class LockCleanerService {
    private static final LockLog log = LockLog.of(LockCleanerService.class);

    private final LocksCorePropertyConfig locksCorePropertyConfig;
    private final LockRegistry lockRegistry;
    private final TaskScheduler threadPoolTaskScheduler;


    @PostConstruct
    public void init() {
        final var trigger = new PeriodicTrigger(locksCorePropertyConfig.getCleanupInterval());
        trigger.setInitialDelay(Duration.ofMinutes(10));
        threadPoolTaskScheduler.schedule(this::cleanAllExpired, trigger);
    }


    public int cleanAll() {
        return lockRegistry.cleanAll();
    }

    public void cleanAllExpired() {
        final var cleaned = lockRegistry.cleanAll(locksCorePropertyConfig.getMaxAge());
        log.debugIfEnabled("cleaned {} expired locks", cleaned);

    }

    public int clean(final LockDescriptor descriptor) {
        return lockRegistry.clean(descriptor);
    }
}
