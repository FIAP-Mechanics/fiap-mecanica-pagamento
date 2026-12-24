package com.fiap.mecanica.pagamento.application.usecase;

import com.fiap.mecanica.pagamento.application.port.in.ConsultarOrcamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.out.OrcamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.PagamentoGateway;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.domain.Pagamento;
import com.fiap.mecanica.pagamento.exception.OrcamentoNaoEncontradoException;
import lombok.AllArgsConstructor;

import java.util.Optional;

@AllArgsConstructor
public class ConsultarOrcamentoInteractor implements ConsultarOrcamentoUseCase {

    private final OrcamentoGateway orcamentoGateway;
    private final PagamentoGateway pagamentoGateway;

    @Override
    public Resultado buscar(String osId) {
        Orcamento orcamento = orcamentoGateway.buscar(osId)
                .orElseThrow(() -> new OrcamentoNaoEncontradoException(osId));
        Optional<Pagamento> pagamento = orcamento.getPagamentoId() == null
                ? pagamentoGateway.buscarUltimoDaOrdemServico(osId)
                : pagamentoGateway.buscar(orcamento.getPagamentoId());
        return new Resultado(orcamento, pagamento.orElse(null));
    }
}
