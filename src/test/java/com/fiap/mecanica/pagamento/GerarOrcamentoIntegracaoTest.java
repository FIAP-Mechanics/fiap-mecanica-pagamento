package com.fiap.mecanica.pagamento;

import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import com.fiap.mecanica.pagamento.suporte.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.core.Message;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class GerarOrcamentoIntegracaoTest extends IntegracaoTest {

    private static final String GERAR = "pagamento.gerar-orcamento";
    private static final String ENVIADO = "pagamento.orcamento-enviado";
    private static final String FALHOU = "pagamento.orcamento-falhou";

    @Test
    void deveCriarACobrancaPublicarOEventoEEnviarOEmail() {
        gerarOrcamento();

        assertThat(tiposPublicados()).containsExactly(ENVIADO);
        Evento evento = ultimoEvento(ENVIADO);
        assertThat(evento.conteudo().get("versao").asInt()).isEqualTo(1);
        assertThat(evento.conteudo().get("tipo").asString()).isEqualTo(ENVIADO);
        assertThat(evento.dados().get("valorTotal").isNumber()).isTrue();
        assertThat(evento.dados().get("valorTotal").decimalValue()).isEqualByComparingTo("300.00");
        assertThat(evento.dados().get("linkPagamento").asString()).startsWith("https://pagar.example/pref-");
        assertThat(evento.dados().get("expiraEm").asString()).isEqualTo("2099-01-01T12:00:00Z");
        assertThat(evento.cabecalhos()).containsEntry("X-Request-ID", "req-" + osId);

        var requisicao = MERCADO_PAGO.requisicoes("criar-preferencia").getFirst();
        assertThat(requisicao.autorizacao()).isEqualTo("Bearer token-de-teste");
        assertThat(requisicao.corpo().get("external_reference").asString()).isEqualTo(osId);
        assertThat(requisicao.corpo().get("expires").asBoolean()).isTrue();
        assertThat(requisicao.corpo().get("expiration_date_to").asString()).isEqualTo("2099-01-01T12:00:00.000+00:00");
        assertThat(requisicao.corpo().get("notification_url").asString()).isEqualTo("https://oficina.example/pagamentos/webhook");
        assertThat(requisicao.corpo().get("items").get(0).get("unit_price").decimalValue()).isEqualByComparingTo("300.00");
        assertThat(requisicao.corpo().toString()).doesNotContain("Ana", "ana@example.com");

        ArgumentCaptor<SimpleMailMessage> email = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, timeout(5000)).send(email.capture());
        assertThat(email.getValue().getTo()).containsExactly("ana@example.com");
        assertThat(email.getValue().getText())
                .contains("Olá, Ana", "2x Troca de óleo", "200,20", "2x Filtro", "99,80", "300,00", "https://pagar.example/pref-");
    }

    @Test
    void deveDescartarMensagemDuplicadaEReenviarOResultadoAoComandoRepetido() {
        UUID id = enviarEAguardar(GERAR, dadosDoOrcamento());
        enviar(id, GERAR, dadosDoOrcamento());
        enviarEAguardar(GERAR, dadosDoOrcamento());

        assertThat(tiposPublicados()).containsExactly(ENVIADO, ENVIADO);
        assertThat(MERCADO_PAGO.requisicoes("criar-preferencia")).hasSize(1);
        verify(mailSender, timeout(5000).times(1)).send(any(SimpleMailMessage.class));
    }

    @Test
    void deveFalharSemChamarOMercadoPagoQuandoOTotalForZero() {
        enviarEAguardar(GERAR, "{\"cliente\":{\"id\":7},\"servicos\":[],\"expiraEm\":\"2099-01-01T12:00:00Z\"}");

        assertThat(tiposPublicados()).containsExactly(FALHOU);
        assertThat(ultimoEvento(FALHOU).dados().get("motivo").asString()).isEqualTo("Orçamento sem valor a cobrar");
        assertThat(MERCADO_PAGO.requisicoes("criar-preferencia")).isEmpty();
    }

    @Test
    void deveFalharQuandoOMercadoPagoRecusarACobrancaERepetirOMesmoResultado() {
        MERCADO_PAGO.falhar("criar-preferencia", 400, 1);

        enviarEAguardar(GERAR, dadosDoOrcamento());
        enviarEAguardar(GERAR, dadosDoOrcamento());

        assertThat(tiposPublicados()).containsExactly(FALHOU, FALHOU);
        assertThat(situacao()).isEqualTo(SituacaoOrcamento.FALHOU);
    }

    @Test
    void deveTentarDeNovoQuandoAFalhaForTemporaria() {
        MERCADO_PAGO.falhar("criar-preferencia", 503, 1);
        MERCADO_PAGO.falhar("criar-preferencia", 429, 1);

        gerarOrcamento();

        assertThat(tiposPublicados()).containsExactly(ENVIADO);
        assertThat(MERCADO_PAGO.requisicoes("criar-preferencia")).hasSize(3);
    }

    @Test
    void deveIrParaADlqDepoisDeEsgotarAsTentativasEAceitarOReenvio() {
        MERCADO_PAGO.falhar("criar-preferencia", 500, 5);
        enviar(GERAR, dadosDoOrcamento());

        assertThat(rabbitTemplate.receive(FILA_ERROS, 15000)).isNotNull();
        assertThat(MERCADO_PAGO.requisicoes("criar-preferencia")).hasSize(5);
        assertThat(tiposPublicados()).isEmpty();

        gerarOrcamento();
        assertThat(tiposPublicados()).containsExactly(ENVIADO);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "isto não é json",
            "null",
            "{\"tipo\":\"pagamento.cancelar-cobranca\",\"versao\":1}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.cancelar-cobranca\",\"versao\":1}",
            "{\"id\":\"ID\",\"versao\":1,\"osId\":\"ID\"}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.cancelar-cobranca\",\"versao\":2,\"osId\":\"ID\"}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.cancelar-cobranca\",\"osId\":\"ID\"}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.desconhecido\",\"versao\":1,\"osId\":\"ID\"}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.gerar-orcamento\",\"versao\":1,\"osId\":\"ID\"}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.gerar-orcamento\",\"versao\":1,\"osId\":\"ID\",\"dados\":[]}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.gerar-orcamento\",\"versao\":1,\"osId\":\"ID\",\"dados\":{\"expiraEm\":\"x\"}}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.gerar-orcamento\",\"versao\":1,\"osId\":\"ID\",\"dados\":{}}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.gerar-orcamento\",\"versao\":1,\"osId\":\"ID\",\"dados\":{\"cliente\":{}}}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.gerar-orcamento\",\"versao\":1,\"osId\":\"ID\",\"dados\":{\"cliente\":{\"id\":1}}}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.gerar-orcamento\",\"versao\":1,\"osId\":\"ID\",\"dados\":{\"cliente\":{\"id\":1},"
                    + "\"expiraEm\":\"2099-01-01T12:00:00Z\",\"insumos\":[{\"insumoId\":\"a\",\"nome\":\"b\",\"precoUnitario\":-1,\"quantidade\":1}]}}",
            "{\"id\":\"ID\",\"tipo\":\"pagamento.gerar-orcamento\",\"versao\":1,\"osId\":\"ID\",\"dados\":{\"cliente\":{\"id\":1},"
                    + "\"expiraEm\":\"2099-01-01T12:00:00Z\",\"servicos\":[{\"servicoId\":1,\"nome\":\"b\",\"valorUnitario\":1,\"quantidade\":0}]}}"
    })
    void deveMandarMensagemInvalidaDiretoParaADlq(String corpo) {
        enviarTexto("pagamento.qualquer", corpo.replace("\"ID\"", "\"" + osId + "\""));

        Message rejeitada = rabbitTemplate.receive(FILA_ERROS, 10000);

        assertThat(rejeitada).isNotNull();
        assertThat(orcamentos.findById(osId)).isEmpty();
    }

    @Test
    void naoDeveDerrubarACobrancaQuandoOEmailFalhar() {
        doThrow(new MailSendException("servidor fora")).when(mailSender).send(any(SimpleMailMessage.class));

        gerarOrcamento();

        verify(mailSender, timeout(5000)).send(any(SimpleMailMessage.class));
        assertThat(tiposPublicados()).containsExactly(ENVIADO);
        assertThat(situacao()).isEqualTo(SituacaoOrcamento.AGUARDANDO_PAGAMENTO);
    }
}
