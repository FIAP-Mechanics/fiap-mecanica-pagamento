package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.gateway;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.mapper.OrcamentoJpaMapper;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository.OrcamentoSpringDataRepository;
import com.fiap.mecanica.pagamento.application.port.out.OrcamentoGateway;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@AllArgsConstructor
@Component
@Transactional
public class OrcamentoJpaGateway implements OrcamentoGateway {

    private final OrcamentoSpringDataRepository repository;

    @Override
    public Optional<Orcamento> buscar(String osId) {
        return repository.findById(osId).map(OrcamentoJpaMapper::toDomain);
    }

    @Override
    public Optional<Orcamento> buscarComTrava(String osId) {
        return repository.buscarComTrava(osId).map(OrcamentoJpaMapper::toDomain);
    }

    @Override
    public void salvar(Orcamento orcamento) {
        repository.save(OrcamentoJpaMapper.toJpaEntity(orcamento));
    }

    @Override
    public List<String> selecionarParaConsulta(Instant agora, Instant prazoMinimoDosCancelados, int limite) {
        return repository.selecionarParaConsulta(agora, prazoMinimoDosCancelados, limite);
    }
}
