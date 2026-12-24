package com.fiap.mecanica.pagamento.adapter.out.messaging;

import com.fiap.mecanica.pagamento.adapter.ContextoLog;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.OutboxJpaEntity;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository.OutboxSpringDataRepository;
import com.fiap.mecanica.pagamento.application.port.out.EventoGateway;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import io.micrometer.tracing.propagation.Propagator;
import lombok.AllArgsConstructor;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Component
@AllArgsConstructor
public class OutboxEventoGateway implements EventoGateway {

    private static final int VERSAO = 1;

    private final OutboxSpringDataRepository repository;
    private final JsonMapper jsonMapper;
    private final Tracer tracer;
    private final Propagator propagator;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void publicar(String tipo, String osId, Map<String, Object> dados) {
        UUID id = UUID.randomUUID();
        Instant agora = Instant.now();
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("id", id);
        envelope.put("tipo", tipo);
        envelope.put("versao", VERSAO);
        envelope.put("osId", osId);
        envelope.put("ocorridoEm", agora);
        envelope.put("dados", dados);

        repository.save(OutboxJpaEntity.builder()
                .mensagemId(id)
                .tipo(tipo)
                .conteudo(jsonMapper.writeValueAsString(envelope))
                .traceparent(traceparentAtual())
                .requestId(MDC.get(ContextoLog.MDC_REQUEST_ID))
                .criadaEm(agora)
                .build());
    }

    private String traceparentAtual() {
        Span span = tracer.currentSpan();
        if (span == null) {
            return null;
        }
        Map<String, String> cabecalhos = new HashMap<>();
        propagator.inject(span.context(), cabecalhos, Map::put);
        return cabecalhos.get(ContextoLog.HEADER_TRACEPARENT);
    }
}
