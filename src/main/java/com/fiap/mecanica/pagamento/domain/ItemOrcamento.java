package com.fiap.mecanica.pagamento.domain;

import java.math.BigDecimal;

public record ItemOrcamento(TipoItem tipo, String itemId, String nome, BigDecimal valorUnitario, int quantidade) {

    public BigDecimal subtotal() {
        return valorUnitario.multiply(BigDecimal.valueOf(quantidade));
    }

    ItemOrcamento somar(int quantidadeAdicional) {
        return new ItemOrcamento(tipo, itemId, nome, valorUnitario, Math.addExact(quantidade, quantidadeAdicional));
    }

    boolean mesmoItem(ItemOrcamento outro) {
        return tipo == outro.tipo && itemId.equals(outro.itemId);
    }
}
