package com.fiap.mecanica.pagamento.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Pagamento {

    private String id;
    private String osId;
    private BigDecimal valor;
    private SituacaoPagamento situacao;
    private Instant pagoEm;
    private String motivo;
    private boolean foraDaSaga;
    private Instant atualizadoEm;
}
