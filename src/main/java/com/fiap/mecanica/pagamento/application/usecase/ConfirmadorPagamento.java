package com.fiap.mecanica.pagamento.application.usecase;

import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway.PagamentoExterno;
import com.fiap.mecanica.pagamento.application.port.out.OrcamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.PagamentoGateway;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.domain.Pagamento;
import com.fiap.mecanica.pagamento.domain.SituacaoPagamento;
import lombok.AllArgsConstructor;

import java.time.Instant;

@AllArgsConstructor
public class ConfirmadorPagamento {

    private final OrcamentoGateway orcamentoGateway;
    private final PagamentoGateway pagamentoGateway;
    private final PublicadorEventos eventos;

    void confirmar(Orcamento orcamento, PagamentoExterno externo) {
        Pagamento pagamento = registrar(externo, SituacaoPagamento.CONFIRMADO, false);
        orcamento.confirmar(pagamento.getId());
        orcamentoGateway.salvar(orcamento);
        eventos.pagamentoConfirmado(pagamento);
    }

    Pagamento registrar(PagamentoExterno externo, SituacaoPagamento situacao, boolean foraDaSaga) {
        Instant agora = Instant.now();
        Pagamento pagamento = Pagamento.builder()
                .id(externo.id())
                .osId(externo.osId())
                .valor(externo.valor())
                .situacao(situacao)
                .pagoEm(externo.aprovado() && externo.aprovadoEm() == null ? agora : externo.aprovadoEm())
                .motivo(externo.recusado() ? motivoDaRecusa(externo) : null)
                .foraDaSaga(foraDaSaga)
                .atualizadoEm(agora)
                .build();
        pagamentoGateway.salvar(pagamento);
        return pagamento;
    }

    private static String motivoDaRecusa(PagamentoExterno externo) {
        return externo.statusDetalhe() == null ? "Pagamento recusado" : externo.statusDetalhe();
    }
}
