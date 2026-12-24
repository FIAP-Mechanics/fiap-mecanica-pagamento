package com.fiap.mecanica.pagamento;

import com.fiap.mecanica.pagamento.application.port.in.ConciliarPagamentoUseCase;
import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import com.fiap.mecanica.pagamento.suporte.IntegracaoTest;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class ConciliarPagamentoIntegracaoTest extends IntegracaoTest {

    private static final String ENVIADO = "pagamento.orcamento-enviado";
    private static final String CONFIRMADO = "pagamento.pagamento-confirmado";
    private static final String RECUSADO = "pagamento.pagamento-recusado";

    @Autowired
    private ConciliarPagamentoUseCase conciliar;

    @RepeatedTest(3)
    void deveConfirmarUmaSoVezQuandoWebhookEConsultaChegaremJuntos() {
        gerarOrcamento();
        String pagamentoId = MERCADO_PAGO.pagar(osId, "approved", "300");

        CompletableFuture.allOf(IntStream.range(0, 10)
                .mapToObj(i -> CompletableFuture.runAsync(i % 2 == 0
                        ? () -> conciliar.processarNotificacao(pagamentoId)
                        : conciliar::consultarCobrancas))
                .toArray(CompletableFuture[]::new)).join();

        assertThat(situacao()).isEqualTo(SituacaoOrcamento.PAGO);
        assertThat(tiposPublicados()).containsExactly(ENVIADO, CONFIRMADO);
        assertThat(ultimoEvento(CONFIRMADO).dados().get("valor").decimalValue()).isEqualByComparingTo("300.00");
    }

    @ParameterizedTest
    @CsvSource({"approved,299.99,BRL", "approved,300.00,ARS", "pending,300.00,BRL", "in_process,300.00,BRL", "cancelled,300.00,BRL"})
    void deveContinuarEsperandoQuandoOPagamentoNaoQuitarOOrcamento(String status, String valor, String moeda) {
        gerarOrcamento();
        MERCADO_PAGO.pagar(osId, status, valor, moeda);

        conciliar.consultarCobrancas();

        assertThat(situacao()).isEqualTo(SituacaoOrcamento.AGUARDANDO_PAGAMENTO);
        assertThat(tiposPublicados()).containsExactly(ENVIADO);
    }

    @Test
    void naoDeveConfirmarPagamentoDeOutraReferencia() {
        gerarOrcamento();

        conciliar.processarNotificacao(MERCADO_PAGO.pagar(UUID.randomUUID().toString(), "approved", "300.00"));
        conciliar.processarNotificacao("999999");

        assertThat(situacao()).isEqualTo(SituacaoOrcamento.AGUARDANDO_PAGAMENTO);
    }

    @Test
    void deveInformarSoAPrimeiraRecusaEDeixarOCancelamentoResolverUmPagamentoPosterior() {
        gerarOrcamento();
        String recusado = MERCADO_PAGO.pagar(osId, "rejected", "300.00");
        conciliar.consultarCobrancas();
        conciliar.processarNotificacao(recusado);
        conciliar.processarNotificacao(MERCADO_PAGO.pagar(osId, "rejected", "300.00"));
        String aprovado = MERCADO_PAGO.pagar(osId, "approved", "300.00");
        conciliar.processarNotificacao(aprovado);

        assertThat(tiposPublicados()).containsExactly(ENVIADO, RECUSADO);
        assertThat(ultimoEvento(RECUSADO).dados().get("pagamentoId").asString()).isEqualTo(recusado);
        assertThat(ultimoEvento(RECUSADO).dados().get("motivo").asString()).isEqualTo("cc_rejected_insufficient_amount");

        cancelar();
        assertThat(tiposPublicados()).containsExactly(ENVIADO, RECUSADO, CONFIRMADO);
        assertThat(ultimoEvento(CONFIRMADO).dados().get("pagamentoId").asString()).isEqualTo(aprovado);
    }

    @Test
    void devePreferirOPagamentoAprovadoQuandoAConsultaTrouxerTambemUmRecusado() {
        gerarOrcamento();
        MERCADO_PAGO.pagar(osId, "rejected", "300.00");
        MERCADO_PAGO.pagar(osId, "approved", "300.00");

        conciliar.consultarCobrancas();

        assertThat(tiposPublicados()).containsExactly(ENVIADO, CONFIRMADO);
    }

    @Test
    void deveEstornarOSegundoPagamentoDaMesmaCobranca() {
        gerarOrcamento();
        conciliar.processarNotificacao(MERCADO_PAGO.pagar(osId, "approved", "300.00"));
        String duplicado = MERCADO_PAGO.pagar(osId, "approved", "300.00");

        conciliar.processarNotificacao(duplicado);

        assertThat(MERCADO_PAGO.estornosEfetivos()).containsExactly(duplicado);
        assertThat(tiposPublicados()).containsExactly(ENVIADO, CONFIRMADO);
    }

    @Test
    void deveSeguirParaAProximaConsultaQuandoOMercadoPagoFalhar() {
        gerarOrcamento();
        MERCADO_PAGO.pagar(osId, "approved", "300.00");
        MERCADO_PAGO.falhar("buscar", 500, 1);

        conciliar.consultarCobrancas();
        assertThat(situacao()).isEqualTo(SituacaoOrcamento.AGUARDANDO_PAGAMENTO);
        conciliar.consultarCobrancas();

        assertThat(situacao()).isEqualTo(SituacaoOrcamento.PAGO);
    }
}
