package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.PagamentoJpaEntity;
import com.fiap.mecanica.pagamento.domain.SituacaoPagamento;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PagamentoSpringDataRepository extends JpaRepository<PagamentoJpaEntity, String> {

    Optional<PagamentoJpaEntity> findFirstByOsIdOrderByAtualizadoEmDesc(String osId);

    List<PagamentoJpaEntity> findBySituacaoAndAtualizadoEmBeforeOrderByAtualizadoEm(
            SituacaoPagamento situacao, Instant limiteDeTempo, Limit limite);
}
