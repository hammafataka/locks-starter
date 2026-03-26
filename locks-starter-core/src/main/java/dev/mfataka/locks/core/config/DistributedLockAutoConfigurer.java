package dev.mfataka.locks.core.config;

import javax.sql.DataSource;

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

import dev.mfataka.locks.api.condition.LocksEnabledCondition;
import dev.mfataka.locks.api.factory.DistributedLock;
import dev.mfataka.locks.api.factory.ReactiveDistributedLock;
import dev.mfataka.locks.api.service.JdbcService;
import dev.mfataka.locks.api.utils.LockLog;
import dev.mfataka.locks.core.aspect.UnifiedLockAspect;
import dev.mfataka.locks.core.factory.DistributedLockRegistry;
import dev.mfataka.locks.core.factory.DistributedLockRegistryImp;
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
    public DistributedLock distributedLock(final DistributedLockRegistry lockRegistry) {
        return lockRegistry.distributedLock();
    }

    @Bean
    public ReactiveDistributedLock reactiveDistributedLock(final DistributedLockRegistry lockRegistry) {
        return lockRegistry.reactiveDistributedLock();
    }

    @Bean
    public DistributedLockRegistry standardReliableFactories(final JdbcService jdbcService) {
        return new DistributedLockRegistryImp(jdbcService);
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
    public LockCleanerService lockCleanerService(final LocksCorePropertyConfig lockPropertyConfig, final DistributedLockRegistry reliableLocks, final TaskScheduler locksTaskScheduler) {
        return new LockCleanerService(lockPropertyConfig, reliableLocks, locksTaskScheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public BlockingLockExecutor blockingLockExecutor(final DistributedLockRegistry reliableFactories) {
        return new BlockingLockExecutor(reliableFactories);
    }

    @Bean
    @ConditionalOnMissingBean
    public ReactiveLockExecutor reactiveLockExecutor(final DistributedLockRegistry reliableFactories) {
        return new ReactiveLockExecutor(reliableFactories);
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
    @ConditionalOnProperty(value = "locks.starter.release-mechanism", havingValue = "DELETE")
    public JdbcService deleteJdbcService(final NamedParameterJdbcTemplate jdbcTemplate, final DataSource dataSource) {
        return new DeleteRecordJdbcService(dataSource, jdbcTemplate);
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(value = "locks.starter.release-mechanism", havingValue = "KEEP")
    public JdbcService keepJdbcService(final NamedParameterJdbcTemplate jdbcTemplate, final DataSource dataSource) {
        return new KeepRecordJdbcService(dataSource, jdbcTemplate);
    }
}
