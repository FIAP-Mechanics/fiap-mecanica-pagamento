package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "mensagem_processada")
public class MensagemProcessadaJpaEntity {

    @Id
    private UUID id;
    @Column(nullable = false)
    private Instant processadaEm;
}
