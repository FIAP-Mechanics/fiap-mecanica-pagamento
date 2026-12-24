package com.fiap.mecanica.pagamento.application.port.out;

import com.fiap.mecanica.pagamento.domain.Orcamento;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CobrancaGateway {
    Preferencia criarPreferencia(Orcamento orcamento);

    void expirarPreferencia(String preferenciaId);

    Optional<PagamentoExterno> buscarPagamento(String pagamentoId);

    List<PagamentoExterno> buscarPagamentosDaOrdemServico(String osId);

    SituacaoEstorno estornar(String pagamentoId);

    enum SituacaoEstorno {
        CONCLUIDO,
        EM_PROCESSAMENTO
    }

    record Preferencia(String id, String link) {
    }

    record PagamentoExterno(
            String id,
            String status,
            String statusDetalhe,
            String osId,
            BigDecimal valor,
            String moeda,
            Instant aprovadoEm
    ) {
        public boolean aprovado() {
            return "approved".equals(status);
        }

        public boolean recusado() {
            return "rejected".equals(status);
        }

        public boolean estornado() {
            return "refunded".equals(status);
        }
    }
}
