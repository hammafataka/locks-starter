package dev.mfataka.locks.api.condition;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Matches when the library is enabled ({@code locks.starter.enabled=true}) and database-backed /
 * distributed locks are enabled ({@code locks.starter.distributed-enabled}, defaults to {@code true}).
 * Guards every bean that requires a {@code DataSource} / the lock table.
 *
 * @author HAMMA FATAKA
 * @project locks-starter
 */
public class DistributedLocksEnabledCondition implements Condition {
    @Override
    public boolean matches(final ConditionContext context, final AnnotatedTypeMetadata metadata) {
        final var environment = context.getEnvironment();
        final var locksEnabled = environment.getProperty("locks.starter.enabled", Boolean.class, false);
        final var distributedEnabled = environment.getProperty("locks.starter.distributed-enabled", Boolean.class, true);
        return locksEnabled && distributedEnabled;
    }
}
