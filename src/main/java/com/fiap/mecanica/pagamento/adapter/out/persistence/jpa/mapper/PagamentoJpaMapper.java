package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.mapper;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.PagamentoJpaEntity;
import com.fiap.mecanica.pagamento.domain.Pagamento;

public class PagamentoJpaMapper {

    private PagamentoJpaMapper() {
    }

    public static Pagamento toDomain(PagamentoJpaEntity entity) {
        return Pagamento.builder()
                .id(entity.getId())
                .osId(entity.getOsId())
                .valor(entity.getValor())
                .situacao(entity.getSituacao())
                .pagoEm(entity.getPagoEm())
                .motivo(entity.getMotivo())
                .foraDaSaga(entity.isForaDaSaga())
                .atualizadoEm(entity.getAtualizadoEm())
                .build();
    }

    public static PagamentoJpaEntity toJpaEntity(Pagamento domain) {
        return PagamentoJpaEntity.builder()
                .id(domain.getId())
                .osId(domain.getOsId())
                .valor(domain.getValor())
                .situacao(domain.getSituacao())
                .pagoEm(domain.getPagoEm())
                .motivo(domain.getMotivo())
                .foraDaSaga(domain.isForaDaSaga())
                .atualizadoEm(domain.getAtualizadoEm())
                .build();
    }
}
