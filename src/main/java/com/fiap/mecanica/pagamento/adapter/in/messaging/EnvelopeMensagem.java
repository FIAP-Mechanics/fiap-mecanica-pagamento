package com.fiap.mecanica.pagamento.adapter.in.messaging;

import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record EnvelopeMensagem(
        UUID id,
        String tipo,
        Integer versao,
        UUID osId,
        Instant ocorridoEm,
        JsonNode dados
) {
}
