package com.fiap.mecanica.pagamento.application.port.in;

import com.fiap.mecanica.pagamento.application.command.GerarOrcamentoCommand;

import java.util.UUID;

public interface GerarOrcamentoUseCase {
    void executar(UUID mensagemId, GerarOrcamentoCommand comando);
}
