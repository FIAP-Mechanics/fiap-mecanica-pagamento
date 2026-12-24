package com.fiap.mecanica.pagamento.application.port.out;

import java.util.UUID;

public interface MensagemProcessadaGateway {
    boolean jaProcessada(UUID id);

    void registrar(UUID id);
}
