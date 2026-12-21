package it.unina.picus.reporting.infrastructure;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * Configurazione del pool dedicato (tattica bulkhead, ADR-030) e dello scheduling
 * per la pulizia periodica dei file di export scaduti.
 */
@Configuration
@EnableScheduling
public class ExportExecutorConfig {

    /**
     * Pool dedicato per l'esecuzione asincrona degli export (ADR-030, QS#31):
     * 1 thread base, massimo 2, coda di 10 job e rifiuto immediato ({@link ThreadPoolExecutor.AbortPolicy})
     * che solleva {@code TaskRejectedException} quando la coda è piena.
     */
    @Bean(name = "exportExecutor")
    public ThreadPoolTaskExecutor exportExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(10);
        executor.setThreadNamePrefix("export-exec-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.AbortPolicy());
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor;
    }

    /**
     * Executor predefinito per le annotazioni {@code @Async} senza qualificatore (es. invio email in {@code identity}),
     * così da mantenere isolato il bulkhead {@code exportExecutor}.
     */
    @Bean(name = "applicationTaskExecutor")
    @Primary
    public ThreadPoolTaskExecutor applicationTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(16);
        executor.setThreadNamePrefix("app-async-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
        return executor;
    }
}
