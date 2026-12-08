package br.com.amigosecreto.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.aop.interceptor.AsyncUncaughtExceptionHandler;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.AsyncConfigurer;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Habilita {@code @Async} (recuperação de senha, research R63). O executor é o do Spring Boot, que já usa
 * threads virtuais ({@code spring.threads.virtual.enabled}). Falha não tratada vira só um aviso com a classe
 * da exceção: a mensagem pode conter dados da pessoa e não é registrada.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class AsyncConfig implements AsyncConfigurer {

    private static final Logger log = LoggerFactory.getLogger(AsyncConfig.class);

    @Override
    public AsyncUncaughtExceptionHandler getAsyncUncaughtExceptionHandler() {
        return (ex, method, params) -> log.warn(
                "Falha em tarefa assíncrona {}: {}",
                method.getName(),
                ex.getClass().getSimpleName());
    }
}
