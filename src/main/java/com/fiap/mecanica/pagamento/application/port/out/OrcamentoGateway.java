package com.fiap.mecanica.pagamento.application.port.out;

import com.fiap.mecanica.pagamento.domain.Orcamento;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrcamentoGateway {
    Optional<Orcamento> buscar(String osId);

    Optional<Orcamento> buscarComTrava(String osId);

    void salvar(Orcamento orcamento);

    List<String> selecionarParaConsulta(Instant agora, Instant prazoMinimoDosCancelados, int limite);
}
