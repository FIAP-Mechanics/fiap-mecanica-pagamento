package com.fiap.mecanica.pagamento;

import com.fiap.mecanica.pagamento.adapter.out.messaging.PublicadorOutbox;
import com.fiap.mecanica.pagamento.application.port.out.EventoGateway;
import com.fiap.mecanica.pagamento.application.port.out.TransacaoGateway;
import com.fiap.mecanica.pagamento.suporte.IntegracaoTest;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.IllegalTransactionStateException;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PublicadorOutboxIntegracaoTest extends IntegracaoTest {

    @Autowired
    private PublicadorOutbox publicador;
    @Autowired
    private EventoGateway eventos;
    @Autowired
    private TransacaoGateway transacao;

    @Test
    void deveManterNaOutboxOEventoQueNaoChegouANenhumaFila() {
        assertThat(eventosPublicados()).isEmpty();
        rabbitAdmin.removeBinding(new Binding(
                FILA_EVENTOS, Binding.DestinationType.QUEUE, "mecanica.eventos", "#", null));
        transacao.executar(() -> eventos.publicar("pagamento.cobranca-cancelada", osId, Map.of()));

        publicador.publicarPendentes();
        publicador.publicarPendentes();
        assertThat(outbox.findTop50ByPublicadaEmIsNullOrderById()).hasSize(1);

        ligarFilaDeEventos();
        assertThat(tiposPublicados()).containsExactly("pagamento.cobranca-cancelada");
    }

    @Test
    void deveManterAOrdemEPublicarUmaVezComDuasReplicas() {
        List<String> esperados = IntStream.range(0, 60).mapToObj(i -> "pagamento.teste-" + i).toList();
        transacao.executar(() -> esperados.forEach(tipo -> eventos.publicar(tipo, osId, Map.of())));

        CompletableFuture.allOf(IntStream.range(0, 4)
                .mapToObj(i -> CompletableFuture.runAsync(publicador::publicarPendentes))
                .toArray(CompletableFuture[]::new)).join();

        assertThat(tiposPublicados()).containsExactlyElementsOf(esperados);
    }

    @Test
    void deveExigirTransacaoParaGravarOEvento() {
        assertThatThrownBy(() -> eventos.publicar("pagamento.teste", osId, Map.of()))
                .isInstanceOf(IllegalTransactionStateException.class);
    }
}
