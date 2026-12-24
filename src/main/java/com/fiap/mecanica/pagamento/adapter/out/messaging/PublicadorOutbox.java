package com.fiap.mecanica.pagamento.adapter.out.messaging;

import com.fiap.mecanica.pagamento.adapter.ContextoLog;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.OutboxJpaEntity;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository.OutboxSpringDataRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class PublicadorOutbox {

    private static final Logger LOGGER = LoggerFactory.getLogger(PublicadorOutbox.class);
    private static final String EXCHANGE_EVENTOS = "mecanica.eventos";
    private static final long CHAVE_TRAVA = 8082L;
    private static final int ESPERA_CONFIRMACAO_SEGUNDOS = 5;

    private final OutboxSpringDataRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private Long ultimaFalha;

    public PublicadorOutbox(OutboxSpringDataRepository repository, RabbitTemplate rabbitTemplate) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
    }

    @Scheduled(fixedDelayString = "${pagamento.outbox-intervalo}")
    @Transactional
    public void publicarPendentes() {
        if (!repository.obterTrava(CHAVE_TRAVA)) {
            return;
        }
        for (OutboxJpaEntity registro : repository.findTop50ByPublicadaEmIsNullOrderById()) {
            if (!publicar(registro)) {
                registrarFalha(registro);
                return;
            }
            registro.setPublicadaEm(Instant.now());
        }
    }

    private boolean publicar(OutboxJpaEntity registro) {
        CorrelationData confirmacao = new CorrelationData(registro.getMensagemId().toString());
        try {
            rabbitTemplate.send(EXCHANGE_EVENTOS, registro.getTipo(), montarMensagem(registro), confirmacao);
            return confirmacao.getFuture().get(ESPERA_CONFIRMACAO_SEGUNDOS, TimeUnit.SECONDS).ack()
                    && confirmacao.getReturned() == null;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return false;
        } catch (AmqpException | ExecutionException | TimeoutException ex) {
            return false;
        }
    }

    private static Message montarMensagem(OutboxJpaEntity registro) {
        MessageBuilder mensagem = MessageBuilder.withBody(registro.getConteudo().getBytes(StandardCharsets.UTF_8));
        mensagem.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        mensagem.setMessageId(registro.getMensagemId().toString());
        if (registro.getTraceparent() != null) {
            mensagem.setHeader(ContextoLog.HEADER_TRACEPARENT, registro.getTraceparent());
        }
        if (registro.getRequestId() != null) {
            mensagem.setHeader(ContextoLog.HEADER_REQUEST_ID, registro.getRequestId());
        }
        return mensagem.build();
    }

    private void registrarFalha(OutboxJpaEntity registro) {
        if (!registro.getId().equals(ultimaFalha)) {
            LOGGER.warn("Evento {} não foi entregue a nenhuma fila e será reenviado até o RabbitMQ confirmar", registro.getTipo());
            ultimaFalha = registro.getId();
        }
    }
}
