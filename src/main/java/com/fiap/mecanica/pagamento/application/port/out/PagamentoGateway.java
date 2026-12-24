package com.fiap.mecanica.pagamento.application.port.out;

import com.fiap.mecanica.pagamento.domain.Pagamento;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PagamentoGateway {
    Optional<Pagamento> buscar(String id);

    Optional<Pagamento> buscarUltimoDaOrdemServico(String osId);

    void salvar(Pagamento pagamento);

    List<String> listarEstornosParados(Instant atualizadosAntesDe, int limite);
}
