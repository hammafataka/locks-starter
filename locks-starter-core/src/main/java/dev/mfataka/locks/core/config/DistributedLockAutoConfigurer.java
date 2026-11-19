package dev.mfataka.locks.core.config;

import javax.sql.DataSource;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import lombok.extern.slf4j.Slf4j;

import dev.mfataka.locks.api.condition.DistributedLocksDisabledCondition;
import dev.mfataka.locks.api.condition.DistributedLocksEnabledCondition;
import dev.mfataka.locks.api.condition.LocksEnabledCondition;
import dev.mfataka.locks.api.factory.DistributedLock;
import dev.mfataka.locks.api.factory.ReactiveDistributedLock;
import dev.mfataka.locks.api.service.JdbcService;
import dev.mfataka.locks.api.utils.LockLog;
import dev.mfataka.locks.core.aspect.UnifiedLockAspect;
import dev.mfataka.locks.core.factory.DistributedLockRegistry;
import dev.mfataka.locks.core.factory.DistributedLockRegistryImp;
import dev.mfataka.locks.core.factory.LocalLockRegistryImp;
import dev.mfataka.locks.core.factory.LockRegistry;
import dev.mfataka.locks.core.resolver.LockMetadataResolver;
import dev.mfataka.locks.core.service.DeleteRecordJdbcService;
import dev.mfataka.locks.core.service.KeepRecordJdbcService;
import dev.mfataka.locks.core.service.LockCleanerService;
import dev.mfataka.locks.core.spel.SpelExpressionEvaluator;
import dev.mfataka.locks.core.strategy.BlockingLockExecutor;
import dev.mfataka.locks.core.strategy.LockExecutionStrategy;
import dev.mfataka.locks.core.strategy.ReactiveLockExecutor;

/**
 * @author HAMMA FATAKA
 * @project locks-starter
 * @date 13.03.2023 10:46
 */
@Slf4j
@Configuration
@Conditional(LocksEnabledCondition.class)
@AutoConfigureAfter(name = {
        "org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration",
        "org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration"
})
@EnableConfigurationProperties(LocksCorePropertyConfig.class)
public class DistributedLockAutoConfigurer {

    @Autowired
    public DistributedLockAutoConfigurer(final LocksCorePropertyConfig config) {
        LockLog.init(config.isDebugEnabled());
    }

    @Bean
    @Conditional(DistributedLocksEnabledCondition.class)
    public DistributedLock distributedLock(final DistributedLockRegistry lockRegistry) {
        return lockRegistry.distributedLock();
    }

    @Bean
    @Conditional(DistributedLocksEnabledCondition.class)
    public ReactiveDistributedLock reactiveDistributedLock(final DistributedLockRegistry lockRegistry) {
        return lockRegistry.reactiveDistributedLock();
    }

    /**
     * Database-backed registry, wired only when distributed locks are enabled. Being a
     * {@link DistributedLockRegistry} it is also the {@link LockRegistry} used for cleanup.
     */
    @Bean
    @Conditional(DistributedLocksEnabledCondition.class)
    public DistributedLockRegistry distributedLockRegistry(final JdbcService jdbcService) {
        return new DistributedLockRegistryImp(jdbcService);
    }

    /**
     * Local (non-distributed) registry, wired when distributed locks are disabled
     * ({@code locks.starter.distributed-enabled=false}). It backs {@code @SimpleLocked} /
     * {@code @ReactiveLocked} (JVM) locks and lock cleanup without requiring a {@code DataSource}.
     */
    @Bean
    @Conditional(DistributedLocksDisabledCondition.class)
    public LockRegistry lockRegistry() {
        log.info("locks-starter: database-backed / distributed locks are disabled; only local (JVM) locks are available");
        return new LocalLockRegistryImp();
    }

    @Bean
    public TaskScheduler locksTaskScheduler() {
        final var threadPoolTaskScheduler = new ThreadPoolTaskScheduler();
        threadPoolTaskScheduler.setPoolSize(2);
        threadPoolTaskScheduler.initialize();
        threadPoolTaskScheduler.setThreadNamePrefix("DistributedLock-");
        threadPoolTaskScheduler.setWaitForTasksToCompleteOnShutdown(false);
        return threadPoolTaskScheduler;
    }

    @Bean
    @ConditionalOnMissingBean
    public LockCleanerService lockCleanerService(final LocksCorePropertyConfig lockPropertyConfig, final LockRegistry lockRegistry, final TaskScheduler locksTaskScheduler) {
        return new LockCleanerService(lockPropertyConfig, lockRegistry, locksTaskScheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public BlockingLockExecutor blockingLockExecutor(final ObjectProvider<DistributedLockRegistry> distributedLockRegistry) {
        return new BlockingLockExecutor(distributedLockRegistry.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    public ReactiveLockExecutor reactiveLockExecutor(final ObjectProvider<DistributedLockRegistry> distributedLockRegistry) {
        return new ReactiveLockExecutor(distributedLockRegistry.getIfAvailable());
    }

    @Bean
    @ConditionalOnMissingBean
    public SpelExpressionEvaluator evaluator() {
        return new SpelExpressionEvaluator();
    }

    @Bean
    @ConditionalOnMissingBean
    public LockMetadataResolver lockMetadataResolver(final SpelExpressionEvaluator spelExpressionEvaluator) {
        return new LockMetadataResolver(spelExpressionEvaluator);
    }

    @Bean
    @ConditionalOnMissingBean
    public LockExecutionStrategy lockExecutionStrategy(final BlockingLockExecutor blockingLockExecutor, final ReactiveLockExecutor reactiveLockExecutor) {
        return new LockExecutionStrategy(blockingLockExecutor, reactiveLockExecutor);
    }


    @Bean
    @ConditionalOnMissingBean
    public UnifiedLockAspect unifiedLockAspect(final LockExecutionStrategy strategy, final LockMetadataResolver resolver) {
        return new UnifiedLockAspect(strategy, resolver);
    }


    @Bean
    @ConditionalOnMissingBean
    @Conditional(DistributedLocksEnabledCondition.class)
    @ConditionalOnProperty(value = "locks.starter.release-mechanism", havingValue = "DELETE")
    public JdbcService deleteJdbcService(final NamedParameterJdbcTemplate jdbcTemplate, final DataSource dataSource) {
        return new DeleteRecordJdbcService(dataSource, jdbcTemplate);
    }

    @Bean
    @ConditionalOnMissingBean
    @Conditional(DistributedLocksEnabledCondition.class)
    @ConditionalOnProperty(value = "locks.starter.release-mechanism", havingValue = "KEEP")
    public JdbcService keepJdbcService(final NamedParameterJdbcTemplate jdbcTemplate, final DataSource dataSource) {
        return new KeepRecordJdbcService(dataSource, jdbcTemplate);
    }
}
