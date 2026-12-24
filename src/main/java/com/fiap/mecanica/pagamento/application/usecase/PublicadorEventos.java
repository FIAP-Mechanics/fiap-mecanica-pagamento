package com.fiap.mecanica.pagamento.application.usecase;

import com.fiap.mecanica.pagamento.application.port.out.EventoGateway;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.domain.Pagamento;
import lombok.AllArgsConstructor;

import java.util.LinkedHashMap;
import java.util.Map;

@AllArgsConstructor
public class PublicadorEventos {

    private final EventoGateway eventoGateway;

    void orcamentoEnviado(Orcamento orcamento) {
        eventoGateway.publicar("pagamento.orcamento-enviado", orcamento.getOsId(), Map.of(
                "valorTotal", orcamento.getValorTotal(),
                "linkPagamento", orcamento.getLinkPagamento(),
                "expiraEm", orcamento.getExpiraEm()));
    }

    void orcamentoFalhou(Orcamento orcamento) {
        eventoGateway.publicar("pagamento.orcamento-falhou", orcamento.getOsId(),
                Map.of("motivo", orcamento.getMotivoFalha()));
    }

    void pagamentoConfirmado(Pagamento pagamento) {
        eventoGateway.publicar("pagamento.pagamento-confirmado", pagamento.getOsId(), Map.of(
                "pagamentoId", pagamento.getId(),
                "valor", pagamento.getValor(),
                "pagoEm", pagamento.getPagoEm()));
    }

    void pagamentoRecusado(Pagamento pagamento) {
        eventoGateway.publicar("pagamento.pagamento-recusado", pagamento.getOsId(),
                Map.of("pagamentoId", pagamento.getId(), "motivo", pagamento.getMotivo()));
    }

    void cobrancaCancelada(String osId) {
        eventoGateway.publicar("pagamento.cobranca-cancelada", osId, Map.of());
    }

    void pagamentoEstornado(Pagamento pagamento) {
        eventoGateway.publicar("pagamento.pagamento-estornado", pagamento.getOsId(),
                Map.of("pagamentoId", pagamento.getId(), "valor", pagamento.getValor()));
    }

    void estornoFalhou(String osId, String pagamentoId, String motivo) {
        Map<String, Object> dados = new LinkedHashMap<>();
        dados.put("pagamentoId", pagamentoId);
        dados.put("motivo", motivo);
        eventoGateway.publicar("pagamento.estorno-falhou", osId, dados);
    }
}
