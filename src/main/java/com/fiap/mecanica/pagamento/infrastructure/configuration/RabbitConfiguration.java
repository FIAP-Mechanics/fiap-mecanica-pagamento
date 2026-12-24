package com.fiap.mecanica.pagamento.infrastructure.configuration;

import com.fiap.mecanica.pagamento.exception.MensagemInvalidaException;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.amqp.autoconfigure.RabbitListenerRetrySettingsCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitConfiguration {

    private static final String FILA_COMANDOS = "pagamento.comandos";
    private static final String FILA_ERROS = FILA_COMANDOS + ".dlq";

    @Bean
    public TopicExchange comandosExchange() {
        return new TopicExchange("mecanica.comandos");
    }

    @Bean
    public TopicExchange eventosExchange() {
        return new TopicExchange("mecanica.eventos");
    }

    @Bean
    public Queue comandosQueue() {
        return QueueBuilder.durable(FILA_COMANDOS)
                .deadLetterExchange("")
                .deadLetterRoutingKey(FILA_ERROS)
                .build();
    }

    @Bean
    public Queue comandosDlq() {
        return QueueBuilder.durable(FILA_ERROS).build();
    }

    @Bean
    public Binding comandosBinding() {
        return BindingBuilder.bind(comandosQueue()).to(comandosExchange()).with("pagamento.#");
    }

    @Bean
    public RabbitListenerRetrySettingsCustomizer naoRepetirMensagemInvalida() {
        return configuracao -> configuracao.getExceptionExcludes().add(MensagemInvalidaException.class);
    }
}
