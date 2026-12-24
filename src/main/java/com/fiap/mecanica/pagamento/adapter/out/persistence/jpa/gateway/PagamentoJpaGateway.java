package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.gateway;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.PagamentoJpaEntity;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.mapper.PagamentoJpaMapper;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository.PagamentoSpringDataRepository;
import com.fiap.mecanica.pagamento.application.port.out.PagamentoGateway;
import com.fiap.mecanica.pagamento.domain.Pagamento;
import com.fiap.mecanica.pagamento.domain.SituacaoPagamento;
import lombok.AllArgsConstructor;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@AllArgsConstructor
@Component
@Transactional
public class PagamentoJpaGateway implements PagamentoGateway {

    private final PagamentoSpringDataRepository repository;

    @Override
    public Optional<Pagamento> buscar(String id) {
        return repository.findById(id).map(PagamentoJpaMapper::toDomain);
    }

    @Override
    public Optional<Pagamento> buscarUltimoDaOrdemServico(String osId) {
        return repository.findFirstByOsIdOrderByAtualizadoEmDesc(osId).map(PagamentoJpaMapper::toDomain);
    }

    @Override
    public void salvar(Pagamento pagamento) {
        repository.save(PagamentoJpaMapper.toJpaEntity(pagamento));
    }

    @Override
    public List<String> listarEstornosParados(Instant atualizadosAntesDe, int limite) {
        return repository.findBySituacaoAndAtualizadoEmBeforeOrderByAtualizadoEm(
                        SituacaoPagamento.ESTORNANDO, atualizadosAntesDe, Limit.of(limite)).stream()
                .map(PagamentoJpaEntity::getId)
                .toList();
    }
}
