package com.fiap.mecanica.pagamento;

import com.fiap.mecanica.pagamento.adapter.in.scheduling.ConsultaPagamentosJob;
import com.fiap.mecanica.pagamento.application.port.in.CancelarCobrancaUseCase;
import com.fiap.mecanica.pagamento.application.port.in.ConciliarPagamentoUseCase;
import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import com.fiap.mecanica.pagamento.domain.SituacaoPagamento;
import com.fiap.mecanica.pagamento.suporte.IntegracaoTest;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.verifyNoInteractions;

class CancelarCobrancaIntegracaoTest extends IntegracaoTest {

    private static final String ENVIADO = "pagamento.orcamento-enviado";
    private static final String CANCELADA = "pagamento.cobranca-cancelada";
    private static final String CONFIRMADO = "pagamento.pagamento-confirmado";

    @Autowired
    private ConsultaPagamentosJob job;
    @Autowired
    private ConciliarPagamentoUseCase conciliar;
    @Autowired
    private CancelarCobrancaUseCase cancelarCobranca;

    @Test
    void deveExpirarOLinkCancelarERepetirAResposta() {
        gerarOrcamento();

        cancelar();
        cancelar();

        assertThat(tiposPublicados()).containsExactly(ENVIADO, CANCELADA, CANCELADA);
        assertThat(ultimoEvento(CANCELADA).dados().isObject()).isTrue();
        assertThat(ultimoEvento(CANCELADA).dados().isEmpty()).isTrue();
        assertThat(MERCADO_PAGO.requisicoes("atualizar-preferencia")).hasSize(1);
        assertThat(MERCADO_PAGO.requisicoes("atualizar-preferencia").getFirst().corpo().has("expiration_date_to")).isTrue();
    }

    @Test
    void deveCancelarMesmoSemConseguirExpirarOLink() {
        gerarOrcamento();
        MERCADO_PAGO.falhar("atualizar-preferencia", 400, 1);

        cancelar();

        assertThat(tiposPublicados()).containsExactly(ENVIADO, CANCELADA);
    }

    @Test
    void deveResponderPagamentoConfirmadoQuandoJaEstiverPago() {
        gerarOrcamento();
        String pagamentoId = MERCADO_PAGO.pagar(osId, "approved", "300.00");

        cancelar();
        cancelar();

        assertThat(tiposPublicados()).containsExactly(ENVIADO, CONFIRMADO, CONFIRMADO);
        assertThat(ultimoEvento(CONFIRMADO).dados().get("pagamentoId").asString()).isEqualTo(pagamentoId);
        assertThat(ultimoEvento(CONFIRMADO).dados().get("pagoEm").asString()).isEqualTo("2026-12-24T14:00:00Z");
    }

    @Test
    void deveResponderConfirmadoQuandoOPagamentoForConfirmadoDuranteOCancelamento() {
        gerarOrcamento();
        MERCADO_PAGO.umaVezAntesDeResponder("buscar",
                () -> conciliar.processarNotificacao(MERCADO_PAGO.pagar(osId, "approved", "300.00")));

        cancelar();

        assertThat(situacao()).isEqualTo(SituacaoOrcamento.PAGO);
        assertThat(tiposPublicados()).contains(CONFIRMADO).doesNotContain(CANCELADA);
        assertThat(MERCADO_PAGO.estornosEfetivos()).isEmpty();
    }

    @RepeatedTest(5)
    void deveTerUmUnicoDesfechoQuandoPagarECancelarAoMesmoTempo() {
        gerarOrcamento();
        String pagamentoId = MERCADO_PAGO.pagar(osId, "pending", "300.00");
        UUID mensagemId = UUID.randomUUID();
        MERCADO_PAGO.umaVezAntesDeResponder("buscar", () -> MERCADO_PAGO.mudarStatus(pagamentoId, "approved"));

        CompletableFuture<Void> cancelamento = CompletableFuture.runAsync(() -> cancelarCobranca.executar(mensagemId, osId));
        CompletableFuture<Void> notificacao = CompletableFuture.runAsync(() -> conciliar.processarNotificacao(pagamentoId));
        CompletableFuture.allOf(cancelamento, notificacao).join();
        job.executar();

        if (situacao() == SituacaoOrcamento.PAGO) {
            assertThat(tiposPublicados()).contains(CONFIRMADO).doesNotContain(CANCELADA);
            assertThat(MERCADO_PAGO.estornosEfetivos()).isEmpty();
        } else {
            assertThat(tiposPublicados()).containsExactly(ENVIADO, CANCELADA);
            assertThat(MERCADO_PAGO.estornosEfetivos()).containsExactly(pagamentoId);
        }
    }

    @Test
    void deveEstornarPagamentoTardioUmaUnicaVezSemPublicarEvento() {
        gerarOrcamento();
        cancelar();
        String pagamentoId = MERCADO_PAGO.pagar(osId, "approved", "300.00");

        CompletableFuture.allOf(
                CompletableFuture.runAsync(() -> conciliar.processarNotificacao(pagamentoId)),
                CompletableFuture.runAsync(() -> conciliar.processarNotificacao(pagamentoId)),
                CompletableFuture.runAsync(conciliar::consultarCobrancas)).join();
        job.executar();

        assertThat(MERCADO_PAGO.estornosEfetivos()).containsExactly(pagamentoId);
        assertThat(pagamentos.findById(pagamentoId).orElseThrow().getSituacao()).isEqualTo(SituacaoPagamento.ESTORNADO);
        assertThat(tiposPublicados()).containsExactly(ENVIADO, CANCELADA);
    }

    @Test
    void deveRetomarOEstornoTardioInterrompidoSemPublicarEvento() {
        gerarOrcamento();
        cancelar();
        String pagamentoId = MERCADO_PAGO.pagar(osId, "approved", "300.00");
        MERCADO_PAGO.falhar("estornar", 503, 2);

        job.executar();
        assertThat(pagamentos.findById(pagamentoId).orElseThrow().getSituacao()).isEqualTo(SituacaoPagamento.ESTORNANDO);
        job.executar();

        assertThat(pagamentos.findById(pagamentoId).orElseThrow().getSituacao()).isEqualTo(SituacaoPagamento.ESTORNADO);
        assertThat(MERCADO_PAGO.estornosEfetivos()).containsExactly(pagamentoId);
        assertThat(tiposPublicados()).containsExactly(ENVIADO, CANCELADA);
    }

    @Test
    void naoDevePublicarEventoQuandoOEstornoTardioFalhar() {
        gerarOrcamento();
        cancelar();
        String pagamentoId = MERCADO_PAGO.pagar(osId, "approved", "300.00");
        MERCADO_PAGO.falhar("estornar", 400, 1);

        job.executar();
        job.executar();

        assertThat(pagamentos.findById(pagamentoId).orElseThrow().getSituacao()).isEqualTo(SituacaoPagamento.ESTORNO_FALHOU);
        assertThat(MERCADO_PAGO.requisicoes("estornar")).hasSize(1);
        assertThat(tiposPublicados()).containsExactly(ENVIADO, CANCELADA);
    }

    @Test
    void deveCancelarOsDesconhecidaEImpedirCobrancaPosterior() {
        cancelar();
        enviarEAguardar("pagamento.gerar-orcamento", dadosDoOrcamento());

        assertThat(tiposPublicados()).containsExactly(CANCELADA);
        assertThat(MERCADO_PAGO.requisicoes("criar-preferencia")).isEmpty();
        assertThat(situacao()).isEqualTo(SituacaoOrcamento.CANCELADO);
    }

    @Test
    void deveExpirarAPreferenciaCriadaDuranteOCancelamento() {
        MERCADO_PAGO.falhar("atualizar-preferencia", 503, 1);
        MERCADO_PAGO.umaVezAntesDeResponder("criar-preferencia",
                () -> cancelarCobranca.executar(UUID.randomUUID(), osId));

        enviarEAguardar("pagamento.gerar-orcamento", dadosDoOrcamento());

        assertThat(tiposPublicados()).containsExactly(CANCELADA);
        await().until(() -> MERCADO_PAGO.requisicoes("atualizar-preferencia").size() == 1);
        verifyNoInteractions(mailSender);
    }

    @Test
    void deveTentarDeNovoQuandoAConsultaDePagamentosFalhar() {
        gerarOrcamento();
        MERCADO_PAGO.falhar("buscar", 500, 1);

        cancelar();

        assertThat(tiposPublicados()).containsExactly(ENVIADO, CANCELADA);
        assertThat(MERCADO_PAGO.requisicoes("buscar")).hasSize(2);
    }
}
