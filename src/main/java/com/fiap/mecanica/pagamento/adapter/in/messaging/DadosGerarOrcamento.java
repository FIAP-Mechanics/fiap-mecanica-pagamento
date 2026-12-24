package com.fiap.mecanica.pagamento.adapter.in.messaging;

import com.fiap.mecanica.pagamento.application.command.GerarOrcamentoCommand;
import com.fiap.mecanica.pagamento.domain.ItemOrcamento;
import com.fiap.mecanica.pagamento.domain.TipoItem;
import com.fiap.mecanica.pagamento.exception.MensagemInvalidaException;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

record DadosGerarOrcamento(
        ClienteMensagem cliente,
        List<ServicoMensagem> servicos,
        List<InsumoMensagem> insumos,
        Instant expiraEm
) {
    record ClienteMensagem(Long id, String nome, String email) {
    }

    record ServicoMensagem(Long servicoId, String nome, BigDecimal valorUnitario, Integer quantidade) {
    }

    record InsumoMensagem(String insumoId, String nome, BigDecimal precoUnitario, Integer quantidade) {
    }

    GerarOrcamentoCommand paraComando(String osId) {
        if (cliente == null || cliente.id() == null || expiraEm == null) {
            throw new MensagemInvalidaException("Cliente e prazo são obrigatórios para gerar o orçamento");
        }
        List<ItemOrcamento> itens = Stream.concat(
                lista(servicos).map(s -> item(TipoItem.SERVICO, Objects.toString(s.servicoId(), null),
                        s.nome(), s.valorUnitario(), s.quantidade())),
                lista(insumos).map(i -> item(TipoItem.INSUMO, i.insumoId(),
                        i.nome(), i.precoUnitario(), i.quantidade()))
        ).toList();
        return new GerarOrcamentoCommand(osId,
                new GerarOrcamentoCommand.Cliente(cliente.id(), cliente.nome(), cliente.email()), itens, expiraEm);
    }

    private static <T> Stream<T> lista(List<T> itens) {
        return itens == null ? Stream.empty() : itens.stream();
    }

    private static ItemOrcamento item(TipoItem tipo, String id, String nome, BigDecimal valor, Integer quantidade) {
        if (id == null || nome == null || valor == null || valor.signum() < 0 || quantidade == null || quantidade < 1) {
            throw new MensagemInvalidaException("Item de orçamento inválido");
        }
        return new ItemOrcamento(tipo, id, nome, valor, quantidade);
    }
}
