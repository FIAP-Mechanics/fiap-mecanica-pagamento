package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.OutboxJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface OutboxSpringDataRepository extends JpaRepository<OutboxJpaEntity, Long> {

    List<OutboxJpaEntity> findTop50ByPublicadaEmIsNullOrderById();

    @Query(nativeQuery = true, value = "select pg_try_advisory_xact_lock(:chave)")
    boolean obterTrava(long chave);
}
