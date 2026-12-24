package com.fiap.mecanica.pagamento;

import com.fiap.mecanica.pagamento.application.port.in.ConciliarPagamentoUseCase;
import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import com.fiap.mecanica.pagamento.suporte.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiIntegracaoTest extends IntegracaoTest {

    @Autowired
    private ConciliarPagamentoUseCase conciliar;

    @Test
    void deveConfirmarOPagamentoPeloWebhookAssinado() throws Exception {
        gerarOrcamento();
        String pagamentoId = MERCADO_PAGO.pagar(osId, "approved", "300.00");

        notificar(pagamentoId, assinar(pagamentoId, "segredo-de-teste"), "payment", 200);

        await().until(() -> situacao() == SituacaoOrcamento.PAGO);
        assertThat(ultimoEvento("pagamento.pagamento-confirmado").cabecalhos()).containsEntry("X-Request-ID", "req-1");
    }

    @Test
    void deveRejeitarWebhookSemAssinaturaValida() throws Exception {
        gerarOrcamento();
        String pagamentoId = MERCADO_PAGO.pagar(osId, "approved", "300.00");

        notificar(pagamentoId, assinar(pagamentoId, "outro-segredo"), "payment", 401);
        notificar(pagamentoId, assinar("1", "segredo-de-teste"), "payment", 401);
        mockMvc.perform(post("/pagamentos/webhook").param("data.id", pagamentoId)).andExpect(status().isUnauthorized());

        assertThat(MERCADO_PAGO.requisicoes("consultar")).isEmpty();
        assertThat(situacao()).isEqualTo(SituacaoOrcamento.AGUARDANDO_PAGAMENTO);
    }

    @Test
    void deveIgnorarNotificacaoQueNaoSejaDePagamento() throws Exception {
        notificar("123", assinar("123", "segredo-de-teste"), "topic_merchant_order_wh", 200);
        notificar("../1", assinar("../1", "segredo-de-teste"), "payment", 200);

        assertThat(MERCADO_PAGO.requisicoes("consultar")).isEmpty();
    }

    @Test
    void deveResponderAoWebhookMesmoComOMercadoPagoForaDoAr() throws Exception {
        MERCADO_PAGO.falhar("consultar", 500, 1);

        notificar("123", assinar("123", "segredo-de-teste"), "payment", 200);

        await().until(() -> MERCADO_PAGO.requisicoes("consultar").size() == 1);
    }

    @Test
    void deveMostrarOOrcamentoAoDonoEAosFuncionarios() throws Exception {
        gerarOrcamento();
        for (JwtRequestPostProcessor token : new JwtRequestPostProcessor[]{
                cliente(7L), papel("ROLE_ADMIN"), papel("ROLE_ATENDENTE"), papel("ROLE_MECANICO")}) {
            mockMvc.perform(get("/orcamentos/{osId}", osId).with(token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.situacao").value("AGUARDANDO_PAGAMENTO"))
                    .andExpect(jsonPath("$.valorTotal").value(300.00))
                    .andExpect(jsonPath("$.linkPagamento").isNotEmpty())
                    .andExpect(jsonPath("$.servicos[0].servicoId").value(1))
                    .andExpect(jsonPath("$.servicos[0].quantidade").value(2))
                    .andExpect(jsonPath("$.servicos[0].valorUnitario").value(100.10))
                    .andExpect(jsonPath("$.insumos[0].insumoId").value("abc"))
                    .andExpect(jsonPath("$.pagamento").isEmpty());
        }

        String pagamentoId = MERCADO_PAGO.pagar(osId, "approved", "300.00");
        conciliar.processarNotificacao(pagamentoId);
        mockMvc.perform(get("/orcamentos/{osId}", osId).with(cliente(7L)))
                .andExpect(jsonPath("$.situacao").value("PAGO"))
                .andExpect(jsonPath("$.pagamento.pagamentoId").value(pagamentoId))
                .andExpect(jsonPath("$.pagamento.situacao").value("CONFIRMADO"));
    }

    @Test
    void deveEsconderOOrcamentoDeQuemNaoTemAcesso() throws Exception {
        gerarOrcamento();

        mockMvc.perform(get("/orcamentos/{osId}", osId)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/orcamentos/{osId}", osId).with(cliente(8L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.erros[0].codigo").value("entidade-nao-encontrada"));
        mockMvc.perform(get("/orcamentos/{osId}", osId).with(papel("ROLE_CLIENTE"))).andExpect(status().isNotFound());
        mockMvc.perform(get("/orcamentos/{osId}", "inexistente").with(papel("ROLE_ADMIN"))).andExpect(status().isNotFound());
    }

    private void notificar(String pagamentoId, String assinatura, String tipo, int esperado) throws Exception {
        mockMvc.perform(post("/pagamentos/webhook")
                        .queryParam("data.id", pagamentoId).queryParam("type", tipo)
                        .header("x-signature", assinatura).header("x-request-id", "req-1"))
                .andExpect(status().is(esperado));
    }

    private static String assinar(String pagamentoId, String segredo) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(segredo.getBytes(), "HmacSHA256"));
        String texto = "id:" + pagamentoId + ";request-id:req-1;ts:1704908010;";
        return "ts=1704908010,v1=" + HexFormat.of().formatHex(mac.doFinal(texto.getBytes()));
    }

    private static JwtRequestPostProcessor papel(String papel) {
        return jwt().authorities(() -> papel);
    }

    private static JwtRequestPostProcessor cliente(Long id) {
        return jwt().jwt(token -> token.claim("cliente_id", id)).authorities(() -> "ROLE_CLIENTE");
    }
}
