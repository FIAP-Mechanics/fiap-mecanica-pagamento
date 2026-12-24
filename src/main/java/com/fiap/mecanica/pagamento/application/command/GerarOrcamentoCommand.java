package com.fiap.mecanica.pagamento.application.command;

import com.fiap.mecanica.pagamento.domain.ItemOrcamento;

import java.time.Instant;
import java.util.List;

public record GerarOrcamentoCommand(
        String osId,
        Cliente cliente,
        List<ItemOrcamento> itens,
        Instant expiraEm
) {
    public record Cliente(Long id, String nome, String email) {
    }
}
