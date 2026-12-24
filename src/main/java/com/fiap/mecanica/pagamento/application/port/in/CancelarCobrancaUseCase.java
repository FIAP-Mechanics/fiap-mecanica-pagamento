package com.fiap.mecanica.pagamento.application.port.in;

import java.util.UUID;

public interface CancelarCobrancaUseCase {
    void executar(UUID mensagemId, String osId);
}
