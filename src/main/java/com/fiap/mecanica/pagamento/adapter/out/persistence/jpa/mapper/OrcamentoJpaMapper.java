package com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.mapper;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.ItemOrcamentoJpaEmbeddable;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.entity.OrcamentoJpaEntity;
import com.fiap.mecanica.pagamento.domain.ItemOrcamento;
import com.fiap.mecanica.pagamento.domain.Orcamento;

import java.util.ArrayList;
import java.util.stream.Collectors;

public class OrcamentoJpaMapper {

    private OrcamentoJpaMapper() {
    }

    public static Orcamento toDomain(OrcamentoJpaEntity entity) {
        return Orcamento.builder()
                .osId(entity.getOsId())
                .clienteId(entity.getClienteId())
                .itens(entity.getItens().stream()
                        .map(i -> new ItemOrcamento(
                                i.getTipo(), i.getItemId(), i.getNome(), i.getValorUnitario(), i.getQuantidade()))
                        .collect(Collectors.toCollection(ArrayList::new)))
                .valorTotal(entity.getValorTotal())
                .situacao(entity.getSituacao())
                .preferenciaId(entity.getPreferenciaId())
                .linkPagamento(entity.getLinkPagamento())
                .expiraEm(entity.getExpiraEm())
                .pagamentoId(entity.getPagamentoId())
                .motivoFalha(entity.getMotivoFalha())
                .build();
    }

    public static OrcamentoJpaEntity toJpaEntity(Orcamento domain) {
        return OrcamentoJpaEntity.builder()
                .osId(domain.getOsId())
                .clienteId(domain.getClienteId())
                .itens(domain.getItens().stream()
                        .map(i -> new ItemOrcamentoJpaEmbeddable(
                                i.tipo(), i.itemId(), i.nome(), i.valorUnitario(), i.quantidade()))
                        .collect(Collectors.toCollection(ArrayList::new)))
                .valorTotal(domain.getValorTotal())
                .situacao(domain.getSituacao())
                .preferenciaId(domain.getPreferenciaId())
                .linkPagamento(domain.getLinkPagamento())
                .expiraEm(domain.getExpiraEm())
                .pagamentoId(domain.getPagamentoId())
                .motivoFalha(domain.getMotivoFalha())
                .build();
    }
}
