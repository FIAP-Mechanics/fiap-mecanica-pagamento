package com.fiap.mecanica.pagamento;

import com.fiap.mecanica.pagamento.adapter.in.scheduling.ConsultaPagamentosJob;
import com.fiap.mecanica.pagamento.application.port.in.ConciliarPagamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.in.EstornarPagamentoUseCase;
import com.fiap.mecanica.pagamento.domain.SituacaoPagamento;
import com.fiap.mecanica.pagamento.suporte.IntegracaoTest;
import com.fiap.mecanica.pagamento.suporte.SimuladorMercadoPago.Requisicao;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class EstornarPagamentoIntegracaoTest extends IntegracaoTest {

    private static final String ESTORNAR = "pagamento.estornar-pagamento";
    private static final String MOTIVO = "{\"motivo\":\"FALHA_REPARO\"}";
    private static final String ESTORNADO = "pagamento.pagamento-estornado";
    private static final String FALHOU = "pagamento.estorno-falhou";

    @Autowired
    private ConciliarPagamentoUseCase conciliar;
    @Autowired
    private EstornarPagamentoUseCase estornar;
    @Autowired
    private ConsultaPagamentosJob job;

    @Test
    void deveEstornarOTotalUmaVezERepetirAResposta() {
        String pagamentoId = pagar();

        UUID id = enviarEAguardar(ESTORNAR, MOTIVO);
        enviar(id, ESTORNAR, MOTIVO);
        enviarEAguardar(ESTORNAR, MOTIVO);

        assertThat(publicados(ESTORNADO)).hasSize(2);
        assertThat(ultimoEvento(ESTORNADO).dados().get("pagamentoId").asString()).isEqualTo(pagamentoId);
        assertThat(ultimoEvento(ESTORNADO).dados().get("valor").decimalValue()).isEqualByComparingTo("300.00");
        assertThat(MERCADO_PAGO.estornosEfetivos()).containsExactly(pagamentoId);
        assertThat(MERCADO_PAGO.requisicoes("estornar")).hasSize(1);
        assertThat(MERCADO_PAGO.requisicoes("estornar").getFirst().corpo().has("amount")).isFalse();
    }

    @Test
    void naoDeveEstornarDeNovoQuandoARespostaDoPrimeiroEstornoSePerder() {
        String pagamentoId = pagar();
        MERCADO_PAGO.falharDepoisDoEfeito("estornar", 500);

        enviarEAguardar(ESTORNAR, MOTIVO);

        assertThat(MERCADO_PAGO.estornosEfetivos()).containsExactly(pagamentoId);
        assertThat(MERCADO_PAGO.requisicoes("estornar")).hasSize(1);
        assertThat(publicados(ESTORNADO)).hasSize(1);
    }

    @Test
    void deveUsarSempreAMesmaChaveDeIdempotencia() {
        pagar();
        MERCADO_PAGO.falhar("estornar", 503, 2);

        enviarEAguardar(ESTORNAR, MOTIVO);

        assertThat(MERCADO_PAGO.requisicoes("estornar")).hasSize(3);
        assertThat(MERCADO_PAGO.requisicoes("estornar").stream().map(Requisicao::chave).distinct())
                .singleElement().satisfies(chave -> assertThat(UUID.fromString(chave)).isNotNull());
    }

    @Test
    void devePublicarUmSoEventoQuandoComandosConcorrentesEstornarem() {
        String pagamentoId = pagar();
        UUID mensagemId = UUID.randomUUID();

        CompletableFuture.allOf(IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.runAsync(() -> estornar.executar(mensagemId, osId)))
                .toArray(CompletableFuture[]::new)).handle((ok, erro) -> null).join();

        assertThat(MERCADO_PAGO.estornosEfetivos()).containsExactly(pagamentoId);
        assertThat(pagamentos.findById(pagamentoId).orElseThrow().getSituacao()).isEqualTo(SituacaoPagamento.ESTORNADO);
        assertThat(publicados(ESTORNADO)).isNotEmpty();
    }

    @Test
    void deveInformarFalhaDefinitivaERepetirAResposta() {
        String pagamentoId = pagar();
        MERCADO_PAGO.falhar("estornar", 400, 1);

        enviarEAguardar(ESTORNAR, MOTIVO);
        enviarEAguardar(ESTORNAR, MOTIVO);

        assertThat(publicados(FALHOU)).hasSize(2);
        assertThat(ultimoEvento(FALHOU).dados().get("pagamentoId").asString()).isEqualTo(pagamentoId);
        assertThat(ultimoEvento(FALHOU).dados().get("motivo").asString()).contains("400");
        assertThat(MERCADO_PAGO.estornosEfetivos()).isEmpty();
    }

    @Test
    void deveInformarFalhaQuandoOTokenForRecusadoEmTodasAsChamadas() {
        pagar();
        MERCADO_PAGO.falhar("consultar", 401, 2);

        enviarEAguardar(ESTORNAR, MOTIVO);

        assertThat(publicados(FALHOU)).hasSize(1);
    }

    @Test
    void deveInformarFalhaQuandoOMercadoPagoRejeitarOEstorno() {
        pagar();
        MERCADO_PAGO.responderEstornoCom("rejected");

        enviarEAguardar(ESTORNAR, MOTIVO);

        assertThat(publicados(FALHOU)).hasSize(1);
    }

    @Test
    void deveConcluirDepoisOEstornoAceitoEmProcessamento() {
        String pagamentoId = pagar();
        MERCADO_PAGO.responderEstornoCom("in_process");

        enviarEAguardar(ESTORNAR, MOTIVO);
        assertThat(publicados(ESTORNADO)).isEmpty();
        MERCADO_PAGO.mudarStatus(pagamentoId, "refunded");
        job.executar();

        assertThat(publicados(ESTORNADO)).hasSize(1);
    }

    @Test
    void deveInformarFalhaQuandoNaoHouverPagamento() {
        gerarOrcamento();

        enviarEAguardar(ESTORNAR, MOTIVO);

        assertThat(publicados(FALHOU)).hasSize(1);
        assertThat(ultimoEvento(FALHOU).dados().get("pagamentoId").isNull()).isTrue();
    }

    private String pagar() {
        gerarOrcamento();
        String pagamentoId = MERCADO_PAGO.pagar(osId, "approved", "300.00");
        conciliar.processarNotificacao(pagamentoId);
        return pagamentoId;
    }

    private List<String> publicados(String tipo) {
        return tiposPublicados().stream().filter(tipo::equals).toList();
    }
}
