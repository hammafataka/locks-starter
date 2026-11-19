package dev.mfataka.locks.core.config;

import java.time.temporal.ChronoUnit;

import javax.sql.DataSource;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import dev.mfataka.locks.api.enums.LockMode;
import dev.mfataka.locks.api.enums.LockType;
import dev.mfataka.locks.api.service.JdbcService;
import dev.mfataka.locks.core.aspect.UnifiedLockAspect;
import dev.mfataka.locks.core.descriptor.LockDescriptor;
import dev.mfataka.locks.core.factory.DistributedLockRegistry;
import dev.mfataka.locks.core.factory.LockRegistry;
import dev.mfataka.locks.core.strategy.BlockingLockExecutor;
import dev.mfataka.locks.core.strategy.ReactiveLockExecutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies that with {@code locks.starter.distributed-enabled=false} the library boots without any
 * {@code DataSource} / {@link JdbcService} (i.e. it does not demand the lock table to exist) and
 * wires only a local {@link LockRegistry} — no {@link DistributedLockRegistry} bean at all — while the
 * local (JVM) locking infrastructure keeps working.
 *
 * @author HAMMA FATAKA
 * @project locks-starter
 */
class DistributedLocksDisabledTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            // no DataSourceAutoConfiguration and no DataSource bean on purpose
            .withConfiguration(AutoConfigurations.of(DistributedLockAutoConfigurer.class))
            .withPropertyValues("locks.starter.enabled=true", "locks.starter.distributed-enabled=false");

    @Test
    void bootsWithoutDataSourceAndWithoutJdbcService() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(DataSource.class);
            assertThat(context).doesNotHaveBean(JdbcService.class);
            // no distributed registry is created — the type is honest, not a throwing stub
            assertThat(context).doesNotHaveBean(DistributedLockRegistry.class);
            // the "rest" is still wired: local registry + aspect + executors
            assertThat(context).hasSingleBean(LockRegistry.class);
            assertThat(context).hasSingleBean(UnifiedLockAspect.class);
            assertThat(context).hasSingleBean(BlockingLockExecutor.class);
            assertThat(context).hasSingleBean(ReactiveLockExecutor.class);
        });
    }

    @Test
    void requestingADistributedLockFailsFastWhenDisabled() {
        // executors are constructed with a null distributed registry when distributed locks are off
        final var blocking = new BlockingLockExecutor(null);
        final var reactive = new ReactiveLockExecutor(null);

        final var blockingDistributed = new LockDescriptor("x", 0, ChronoUnit.SECONDS, LockType.DISTRIBUTED, LockMode.BLOCKING);
        final var reactiveDistributed = new LockDescriptor("x", 0, ChronoUnit.SECONDS, LockType.DISTRIBUTED, LockMode.REACTIVE);

        assertThatThrownBy(() -> blocking.execute(null, blockingDistributed))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("distributed locks are disabled");
        assertThatThrownBy(() -> reactive.execute(null, reactiveDistributed))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("distributed locks are disabled");
    }
}
