package com.fiap.mecanica.pagamento.infrastructure.configuration;

import io.micrometer.context.ContextRegistry;
import io.micrometer.context.ContextSnapshotFactory;
import io.micrometer.context.integration.Slf4jThreadLocalAccessor;
import io.micrometer.observation.ObservationPredicate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.core.task.support.ContextPropagatingTaskDecorator;
import org.springframework.http.server.observation.ServerRequestObservationContext;

@Configuration
public class ObservabilidadeConfiguration {

    private static final String PREFIXO_ACTUATOR = "/actuator";

    @Bean
    public TaskDecorator propagarContextoParaTarefas() {
        ContextRegistry registro = new ContextRegistry()
                .loadContextAccessors()
                .loadThreadLocalAccessors()
                .registerThreadLocalAccessor(new Slf4jThreadLocalAccessor());
        return new ContextPropagatingTaskDecorator(ContextSnapshotFactory.builder().contextRegistry(registro).build());
    }

    @Bean
    public ObservationPredicate ignorarRequisicoesDoActuator() {
        return (nome, contexto) -> !(contexto instanceof ServerRequestObservationContext servidor
                && servidor.getCarrier().getRequestURI().startsWith(PREFIXO_ACTUATOR));
    }
}
