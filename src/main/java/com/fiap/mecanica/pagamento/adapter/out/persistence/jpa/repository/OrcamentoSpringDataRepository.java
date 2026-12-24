package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.OrcamentoJpaEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OrcamentoSpringDataRepository extends JpaRepository<OrcamentoJpaEntity, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OrcamentoJpaEntity o where o.osId = :osId")
    Optional<OrcamentoJpaEntity> buscarComTrava(String osId);

    @Query(nativeQuery = true, value = """
            update orcamento set consultado_em = :agora
            where os_id in (
                select os_id from orcamento
                where situacao = 'AGUARDANDO_PAGAMENTO'
                   or (situacao = 'CANCELADO' and expira_em > :prazoMinimoDosCancelados)
                order by consultado_em nulls first
                limit :limite
                for update skip locked)
            returning os_id
            """)
    List<String> selecionarParaConsulta(Instant agora, Instant prazoMinimoDosCancelados, int limite);
}
