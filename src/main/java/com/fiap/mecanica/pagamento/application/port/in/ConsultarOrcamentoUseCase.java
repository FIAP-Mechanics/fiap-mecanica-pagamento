package com.fiap.mecanica.pagamento.application.port.in;

import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.domain.Pagamento;

public interface ConsultarOrcamentoUseCase {
    Resultado buscar(String osId);

    record Resultado(Orcamento orcamento, Pagamento pagamento) {
    }
}
