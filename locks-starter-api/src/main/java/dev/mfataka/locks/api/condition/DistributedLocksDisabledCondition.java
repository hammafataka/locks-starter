package dev.mfataka.locks.api.condition;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Matches when the library is enabled ({@code locks.starter.enabled=true}) but database-backed /
 * distributed locks are turned off ({@code locks.starter.distributed-enabled=false}).
 * Complements {@link DistributedLocksEnabledCondition} so that exactly one lock registry is wired.
 *
 * @author HAMMA FATAKA
 * @project locks-starter
 */
public class DistributedLocksDisabledCondition implements Condition {
    @Override
    public boolean matches(final ConditionContext context, final AnnotatedTypeMetadata metadata) {
        final var environment = context.getEnvironment();
        final var locksEnabled = environment.getProperty("locks.starter.enabled", Boolean.class, false);
        final var distributedEnabled = environment.getProperty("locks.starter.distributed-enabled", Boolean.class, true);
        return locksEnabled && !distributedEnabled;
    }
}
