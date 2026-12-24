package com.fiap.mecanica.pagamento.adapter.in.messaging;

import com.fiap.mecanica.pagamento.adapter.ContextoLog;
import com.fiap.mecanica.pagamento.application.port.in.CancelarCobrancaUseCase;
import com.fiap.mecanica.pagamento.application.port.in.EstornarPagamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.in.GerarOrcamentoUseCase;
import com.fiap.mecanica.pagamento.exception.MensagemInvalidaException;
import lombok.AllArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@AllArgsConstructor
public class ComandosPagamentoListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ComandosPagamentoListener.class);
    private static final int VERSAO_SUPORTADA = 1;

    private final JsonMapper jsonMapper;
    private final GerarOrcamentoUseCase gerarOrcamento;
    private final CancelarCobrancaUseCase cancelarCobranca;
    private final EstornarPagamentoUseCase estornarPagamento;

    @RabbitListener(queues = "pagamento.comandos")
    public void receber(Message mensagem) {
        String requestId = mensagem.getMessageProperties().getHeader(ContextoLog.HEADER_REQUEST_ID);
        try (var ignoradoRequestId = MDC.putCloseable(
                ContextoLog.MDC_REQUEST_ID, ContextoLog.resolverRequestId(requestId))) {
            EnvelopeMensagem envelope = lerEnvelope(mensagem.getBody());
            try (var ignoradoOsId = MDC.putCloseable(ContextoLog.MDC_OS_ID, envelope.osId().toString())) {
                processar(envelope);
                LOGGER.atInfo()
                        .addKeyValue("tipo", envelope.tipo())
                        .addKeyValue("mensagem_id", envelope.id())
                        .log("Comando processado");
            }
        }
    }

    private void processar(EnvelopeMensagem envelope) {
        String osId = envelope.osId().toString();
        switch (envelope.tipo()) {
            case "pagamento.gerar-orcamento" -> gerarOrcamento.executar(envelope.id(),
                    ler(envelope.dados(), DadosGerarOrcamento.class).paraComando(osId));
            case "pagamento.cancelar-cobranca" -> cancelarCobranca.executar(envelope.id(), osId);
            case "pagamento.estornar-pagamento" -> estornarPagamento.executar(envelope.id(), osId);
            default -> throw new MensagemInvalidaException("Tipo de comando desconhecido");
        }
    }

    private EnvelopeMensagem lerEnvelope(byte[] corpo) {
        EnvelopeMensagem envelope;
        try {
            envelope = jsonMapper.readerFor(EnvelopeMensagem.class)
                    .with(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                    .readValue(corpo);
        } catch (JacksonException ex) {
            throw new MensagemInvalidaException("Mensagem ilegível");
        }
        if (envelope == null || envelope.id() == null || envelope.osId() == null || envelope.tipo() == null) {
            throw new MensagemInvalidaException("Envelope incompleto");
        }
        if (envelope.versao() == null || envelope.versao() != VERSAO_SUPORTADA) {
            throw new MensagemInvalidaException("Versão de mensagem desconhecida");
        }
        return envelope;
    }

    private <T> T ler(JsonNode dados, Class<T> tipo) {
        if (dados == null || !dados.isObject()) {
            throw new MensagemInvalidaException("Mensagem sem dados");
        }
        try {
            return jsonMapper.treeToValue(dados, tipo);
        } catch (JacksonException ex) {
            throw new MensagemInvalidaException("Dados da mensagem ilegíveis");
        }
    }
}
