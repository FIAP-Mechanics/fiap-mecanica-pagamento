package com.fiap.mecanica.pagamento.application.usecase;

import com.fiap.mecanica.pagamento.application.port.in.ConciliarPagamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway.PagamentoExterno;
import com.fiap.mecanica.pagamento.application.port.out.OrcamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.PagamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.TransacaoGateway;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import com.fiap.mecanica.pagamento.domain.SituacaoPagamento;
import lombok.AllArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.Optional;

@AllArgsConstructor
public class ConciliarPagamentoInteractor implements ConciliarPagamentoUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(ConciliarPagamentoInteractor.class);
    private static final int LIMITE_POR_CICLO = 50;

    private final TransacaoGateway transacao;
    private final OrcamentoGateway orcamentoGateway;
    private final PagamentoGateway pagamentoGateway;
    private final CobrancaGateway cobrancaGateway;
    private final EstornarPagamentoInteractor estorno;
    private final ConfirmadorPagamento confirmador;
    private final PublicadorEventos eventos;
    private final Duration acompanhamentoDosCancelados;

    @Override
    public void processarNotificacao(String pagamentoId) {
        cobrancaGateway.buscarPagamento(pagamentoId).ifPresentOrElse(this::aplicar,
                () -> LOGGER.info("Notificação ignorada: pagamento {} não existe no Mercado Pago", pagamentoId));
    }

    @Override
    public void consultarCobrancas() {
        Instant agora = Instant.now();
        for (String osId : orcamentoGateway.selecionarParaConsulta(
                agora, agora.minus(acompanhamentoDosCancelados), LIMITE_POR_CICLO)) {
            try {
                cobrancaGateway.buscarPagamentosDaOrdemServico(osId).stream()
                        .filter(pagamento -> osId.equals(pagamento.osId()))
                        .sorted(Comparator.comparing(PagamentoExterno::aprovado).reversed())
                        .forEach(this::aplicar);
            } catch (RuntimeException ex) {
                LOGGER.warn("Falha ao consultar os pagamentos da OS {}: {}", osId, ex.getMessage());
            }
        }
    }

    private void aplicar(PagamentoExterno externo) {
        if (externo.osId() == null || !(externo.aprovado() || externo.recusado())) {
            return;
        }
        Optional<String> aEstornar = transacao.executar(() -> orcamentoGateway.buscarComTrava(externo.osId())
                .filter(orcamento -> pagamentoGateway.buscar(externo.id()).isEmpty())
                .flatMap(orcamento -> externo.aprovado()
                        ? aplicarAprovado(orcamento, externo)
                        : aplicarRecusado(orcamento, externo)));
        aEstornar.ifPresent(estorno::estornar);
    }

    private Optional<String> aplicarAprovado(Orcamento orcamento, PagamentoExterno externo) {
        switch (orcamento.getSituacao()) {
            case GERANDO, RECUSADO -> LOGGER.info(
                    "Pagamento {} aprovado será tratado pelo próximo comando da saga", externo.id());
            case AGUARDANDO_PAGAMENTO -> {
                if (orcamento.quitadoPor(externo.osId(), externo.valor(), externo.moeda())) {
                    confirmador.confirmar(orcamento, externo);
                } else {
                    LOGGER.error("Pagamento {} aprovado com valor ou moeda diferente do orçamento", externo.id());
                }
            }
            case PAGO, CANCELADO, FALHOU -> {
                LOGGER.warn("Pagamento {} aprovado fora da saga será estornado", externo.id());
                confirmador.registrar(externo, SituacaoPagamento.ESTORNANDO, true);
                return Optional.of(externo.id());
            }
        }
        return Optional.empty();
    }

    private Optional<String> aplicarRecusado(Orcamento orcamento, PagamentoExterno externo) {
        if (orcamento.getSituacao() == SituacaoOrcamento.AGUARDANDO_PAGAMENTO) {
            orcamento.setSituacao(SituacaoOrcamento.RECUSADO);
            orcamentoGateway.salvar(orcamento);
            eventos.pagamentoRecusado(confirmador.registrar(externo, SituacaoPagamento.RECUSADO, false));
        }
        return Optional.empty();
    }
}
