package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity;

import com.fiap.mecanica.pagamento.domain.SituacaoPagamento;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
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
@Entity
@Table(name = "pagamento", indexes = @Index(name = "idx_pagamento_os", columnList = "osId"))
public class PagamentoJpaEntity {

    @Id
    private String id;
    @Column(length = 36, nullable = false)
    private String osId;
    @Column(precision = 14, scale = 2)
    private BigDecimal valor;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SituacaoPagamento situacao;
    private Instant pagoEm;
    private String motivo;
    private boolean foraDaSaga;
    @Column(nullable = false)
    private Instant atualizadoEm;
}
