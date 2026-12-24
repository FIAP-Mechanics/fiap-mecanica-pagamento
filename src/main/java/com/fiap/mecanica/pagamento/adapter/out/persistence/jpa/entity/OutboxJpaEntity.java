package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "outbox", indexes = @Index(name = "idx_outbox_publicada_em", columnList = "publicadaEm"))
public class OutboxJpaEntity {

    // IDENTITY, e não SEQUENCE: blocos de IDs reservados por réplica quebrariam a ordem de criação.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, unique = true)
    private UUID mensagemId;
    @Column(nullable = false)
    private String tipo;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String conteudo;
    private String traceparent;
    private String requestId;
    @Column(nullable = false)
    private Instant criadaEm;
    private Instant publicadaEm;
}
