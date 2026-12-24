package com.fiap.mecanica.pagamento.domain;

public enum SituacaoOrcamento {
    GERANDO,
    AGUARDANDO_PAGAMENTO,
    RECUSADO,
    PAGO,
    CANCELADO,
    FALHOU
}
