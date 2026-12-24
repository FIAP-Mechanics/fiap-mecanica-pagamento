package com.fiap.mecanica.pagamento.application.port.out;

import com.fiap.mecanica.pagamento.application.command.GerarOrcamentoCommand;
import com.fiap.mecanica.pagamento.domain.Orcamento;

public interface NotificacaoGateway {
    void enviarOrcamento(GerarOrcamentoCommand.Cliente cliente, Orcamento orcamento);
}
