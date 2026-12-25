package com.codeatlas.api.pipeline;

import com.codeatlas.api.ingestion.TempWorkspaceManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.time.Duration;

/**
 * Configures the bounded in-process executor for analysis jobs and scheduled cleanup of
 * any orphaned temporary extraction directories.
 */
@Configuration
@EnableScheduling
public class AsyncConfig {

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);
    public static final String ANALYSIS_EXECUTOR_BEAN = "analysisTaskExecutor";

    private final TempWorkspaceManager tempWorkspaceManager;

    public AsyncConfig(TempWorkspaceManager tempWorkspaceManager) {
        this.tempWorkspaceManager = tempWorkspaceManager;
    }

    @Bean(name = ANALYSIS_EXECUTOR_BEAN)
    public ThreadPoolTaskExecutor analysisTaskExecutor(
            @Value("${codeatlas.analysis.pool-core-size:2}") int corePoolSize,
            @Value("${codeatlas.analysis.pool-max-size:4}") int maxPoolSize,
            @Value("${codeatlas.analysis.queue-capacity:16}") int queueCapacity
    ) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("codeatlas-analysis-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }

    @Scheduled(fixedDelay = 30 * 60 * 1000L, initialDelay = 60 * 1000L)
    public void sweepOrphanedTempWorkspaces() {
        int removed = tempWorkspaceManager.sweepOrphans(Duration.ofHours(1));
        if (removed > 0) {
            log.info("Swept {} orphaned CodeAtlas temporary workspace entries.", removed);
        }
    }
}
