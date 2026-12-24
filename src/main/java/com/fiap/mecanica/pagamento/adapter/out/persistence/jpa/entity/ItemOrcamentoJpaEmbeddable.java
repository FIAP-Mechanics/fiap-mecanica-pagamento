package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity;

import com.fiap.mecanica.pagamento.domain.TipoItem;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class ItemOrcamentoJpaEmbeddable {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoItem tipo;
    @Column(nullable = false)
    private String itemId;
    @Column(nullable = false)
    private String nome;
    @Column(precision = 12, scale = 2, nullable = false)
    private BigDecimal valorUnitario;
    @Column(nullable = false)
    private int quantidade;
}
