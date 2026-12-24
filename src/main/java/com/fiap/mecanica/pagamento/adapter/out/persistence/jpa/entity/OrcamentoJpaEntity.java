package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity;

import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "orcamento")
public class OrcamentoJpaEntity {

    @Id
    @Column(length = 36)
    private String osId;
    private Long clienteId;
    @ElementCollection
    @CollectionTable(name = "orcamento_item", joinColumns = @JoinColumn(name = "os_id"))
    @OrderColumn(name = "posicao")
    private List<ItemOrcamentoJpaEmbeddable> itens;
    @Column(precision = 14, scale = 2, nullable = false)
    private BigDecimal valorTotal;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SituacaoOrcamento situacao;
    private String preferenciaId;
    @Column(columnDefinition = "TEXT")
    private String linkPagamento;
    private Instant expiraEm;
    private String pagamentoId;
    private String motivoFalha;
    @Column(insertable = false, updatable = false)
    private Instant consultadoEm;
}
