package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.gateway;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.MensagemProcessadaJpaEntity;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository.MensagemProcessadaSpringDataRepository;
import com.fiap.mecanica.pagamento.application.port.out.MensagemProcessadaGateway;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@AllArgsConstructor
@Component
@Transactional
public class MensagemProcessadaJpaGateway implements MensagemProcessadaGateway {

    private final MensagemProcessadaSpringDataRepository repository;

    @Override
    public boolean jaProcessada(UUID id) {
        return repository.existsById(id);
    }

    @Override
    public void registrar(UUID id) {
        repository.save(new MensagemProcessadaJpaEntity(id, Instant.now()));
    }
}
