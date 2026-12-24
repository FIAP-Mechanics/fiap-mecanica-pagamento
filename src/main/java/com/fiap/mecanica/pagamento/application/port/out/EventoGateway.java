package com.fiap.mecanica.pagamento.application.port.out;

import java.util.Map;

public interface EventoGateway {
    void publicar(String tipo, String osId, Map<String, Object> dados);
}
