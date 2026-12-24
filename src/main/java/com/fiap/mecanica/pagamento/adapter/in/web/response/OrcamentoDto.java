package com.fiap.mecanica.pagamento.adapter.in.web.response;

import com.fiap.mecanica.pagamento.domain.ItemOrcamento;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.domain.Pagamento;
import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import com.fiap.mecanica.pagamento.domain.SituacaoPagamento;
import com.fiap.mecanica.pagamento.domain.TipoItem;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.function.Function;

@Schema(description = "Orçamento da ordem de serviço")
public record OrcamentoDto(
        String osId,
        SituacaoOrcamento situacao,
        @Schema(example = "300.00") BigDecimal valorTotal,
        String linkPagamento,
        Instant expiraEm,
        List<ServicoDto> servicos,
        List<InsumoDto> insumos,
        @Schema(description = "Ausente enquanto não houver pagamento", nullable = true) PagamentoDto pagamento
) {
    public record ServicoDto(Long servicoId, String nome, BigDecimal valorUnitario, int quantidade) {
    }

    public record InsumoDto(String insumoId, String nome, BigDecimal precoUnitario, int quantidade) {
    }

    public record PagamentoDto(String pagamentoId, SituacaoPagamento situacao, BigDecimal valor, Instant pagoEm) {
    }

    public static OrcamentoDto de(Orcamento orcamento, Pagamento pagamento) {
        return new OrcamentoDto(
                orcamento.getOsId(),
                orcamento.getSituacao(),
                orcamento.getValorTotal(),
                orcamento.getLinkPagamento(),
                orcamento.getExpiraEm(),
                itens(orcamento, TipoItem.SERVICO, i -> new ServicoDto(
                        Long.valueOf(i.itemId()), i.nome(), i.valorUnitario(), i.quantidade())),
                itens(orcamento, TipoItem.INSUMO, i -> new InsumoDto(
                        i.itemId(), i.nome(), i.valorUnitario(), i.quantidade())),
                pagamento == null ? null : new PagamentoDto(
                        pagamento.getId(), pagamento.getSituacao(), pagamento.getValor(), pagamento.getPagoEm()));
    }

    private static <T> List<T> itens(Orcamento orcamento, TipoItem tipo, Function<ItemOrcamento, T> conversao) {
        return orcamento.getItens().stream().filter(i -> i.tipo() == tipo).map(conversao).toList();
    }
}
