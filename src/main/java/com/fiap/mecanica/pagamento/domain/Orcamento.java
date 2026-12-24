package com.fiap.mecanica.pagamento.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Orcamento {

    public static final String MOEDA = "BRL";

    private String osId;
    private Long clienteId;
    @Builder.Default
    private List<ItemOrcamento> itens = new ArrayList<>();
    private BigDecimal valorTotal;
    private SituacaoOrcamento situacao;
    private String preferenciaId;
    private String linkPagamento;
    private Instant expiraEm;
    private String pagamentoId;
    private String motivoFalha;

    public static Orcamento novo(String osId, Long clienteId, List<ItemOrcamento> itens, Instant expiraEm) {
        Orcamento orcamento = Orcamento.builder()
                .osId(osId)
                .clienteId(clienteId)
                .expiraEm(expiraEm)
                .situacao(SituacaoOrcamento.GERANDO)
                .build();
        itens.forEach(orcamento::adicionar);
        orcamento.recalcularTotal();
        return orcamento;
    }

    public static Orcamento canceladoAntesDeGerar(String osId) {
        return Orcamento.builder()
                .osId(osId)
                .valorTotal(BigDecimal.ZERO)
                .situacao(SituacaoOrcamento.CANCELADO)
                .build();
    }

    private void adicionar(ItemOrcamento item) {
        for (int i = 0; i < itens.size(); i++) {
            if (itens.get(i).mesmoItem(item)) {
                itens.set(i, itens.get(i).somar(item.quantidade()));
                return;
            }
        }
        itens.add(item);
    }

    private void recalcularTotal() {
        valorTotal = itens.stream()
                .map(ItemOrcamento::subtotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
    }

    public boolean semValor() {
        return valorTotal.signum() == 0;
    }

    public void registrarCobranca(String preferenciaId, String linkPagamento) {
        this.preferenciaId = preferenciaId;
        this.linkPagamento = linkPagamento;
        this.situacao = SituacaoOrcamento.AGUARDANDO_PAGAMENTO;
    }

    public void falhar(String motivo) {
        this.motivoFalha = motivo;
        this.situacao = SituacaoOrcamento.FALHOU;
    }

    public void confirmar(String pagamentoId) {
        this.pagamentoId = pagamentoId;
        this.situacao = SituacaoOrcamento.PAGO;
    }

    public boolean cancelavel() {
        return situacao == SituacaoOrcamento.GERANDO
                || situacao == SituacaoOrcamento.AGUARDANDO_PAGAMENTO
                || situacao == SituacaoOrcamento.RECUSADO;
    }

    public boolean quitadoPor(String referencia, BigDecimal valor, String moeda) {
        return osId.equals(referencia)
                && valor != null && valorTotal.compareTo(valor) == 0
                && MOEDA.equals(moeda);
    }
}
