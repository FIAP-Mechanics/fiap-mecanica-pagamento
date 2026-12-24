package com.fiap.mecanica.pagamento.application.port.in;

import java.util.UUID;

public interface EstornarPagamentoUseCase {
    void executar(UUID mensagemId, String osId);

    void retomarPendentes();
}
