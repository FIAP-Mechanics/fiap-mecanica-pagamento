package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.MensagemProcessadaJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface MensagemProcessadaSpringDataRepository extends JpaRepository<MensagemProcessadaJpaEntity, UUID> {
}
