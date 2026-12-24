package com.fiap.mecanica.pagamento.application.usecase;

import com.fiap.mecanica.pagamento.application.port.in.EstornarPagamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway.PagamentoExterno;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway.SituacaoEstorno;
import com.fiap.mecanica.pagamento.application.port.out.MensagemProcessadaGateway;
import com.fiap.mecanica.pagamento.application.port.out.OrcamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.PagamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.TransacaoGateway;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.domain.Pagamento;
import com.fiap.mecanica.pagamento.domain.SituacaoPagamento;
import com.fiap.mecanica.pagamento.exception.FalhaDefinitivaCobrancaException;
import lombok.AllArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@AllArgsConstructor
public class EstornarPagamentoInteractor implements EstornarPagamentoUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(EstornarPagamentoInteractor.class);
    private static final int LIMITE_POR_CICLO = 50;

    private final TransacaoGateway transacao;
    private final MensagemProcessadaGateway mensagens;
    private final OrcamentoGateway orcamentoGateway;
    private final PagamentoGateway pagamentoGateway;
    private final CobrancaGateway cobrancaGateway;
    private final PublicadorEventos eventos;
    private final Duration esperaParaRetomar;

    @Override
    public void executar(UUID mensagemId, String osId) {
        Optional<String> aEstornar = transacao.executar(() -> iniciar(mensagemId, osId));
        aEstornar.ifPresent(pagamentoId -> {
            estornar(pagamentoId);
            transacao.executar(() -> mensagens.registrar(mensagemId));
        });
    }

    @Override
    public void retomarPendentes() {
        for (String pagamentoId : pagamentoGateway.listarEstornosParados(
                Instant.now().minus(esperaParaRetomar), LIMITE_POR_CICLO)) {
            try {
                estornar(pagamentoId);
            } catch (RuntimeException ex) {
                LOGGER.warn("Estorno do pagamento {} continua pendente: {}", pagamentoId, ex.getMessage());
            }
        }
    }

    private Optional<String> iniciar(UUID mensagemId, String osId) {
        if (mensagens.jaProcessada(mensagemId)) {
            return Optional.empty();
        }
        Pagamento pagamento = orcamentoGateway.buscarComTrava(osId)
                .map(Orcamento::getPagamentoId)
                .flatMap(pagamentoGateway::buscar)
                .orElse(null);
        if (pagamento == null) {
            eventos.estornoFalhou(osId, null, "Não há pagamento confirmado para estornar");
        } else {
            switch (pagamento.getSituacao()) {
                case ESTORNADO -> eventos.pagamentoEstornado(pagamento);
                case ESTORNO_FALHOU -> eventos.estornoFalhou(osId, pagamento.getId(), pagamento.getMotivo());
                default -> {
                    mudarSituacao(pagamento, SituacaoPagamento.ESTORNANDO, null);
                    return Optional.of(pagamento.getId());
                }
            }
        }
        mensagens.registrar(mensagemId);
        return Optional.empty();
    }

    void estornar(String pagamentoId) {
        SituacaoEstorno situacao;
        String motivoFalha = null;
        try {
            situacao = estornarNoProvedor(pagamentoId);
        } catch (FalhaDefinitivaCobrancaException ex) {
            situacao = estornadoApesarDaFalha(pagamentoId) ? SituacaoEstorno.CONCLUIDO : null;
            motivoFalha = ex.getMessage();
        }
        if (situacao == SituacaoEstorno.EM_PROCESSAMENTO) {
            LOGGER.info("Estorno do pagamento {} aceito e ainda em processamento", pagamentoId);
            return;
        }
        concluir(pagamentoId, situacao == SituacaoEstorno.CONCLUIDO, motivoFalha);
    }

    private SituacaoEstorno estornarNoProvedor(String pagamentoId) {
        return estaEstornado(pagamentoId) ? SituacaoEstorno.CONCLUIDO : cobrancaGateway.estornar(pagamentoId);
    }

    private boolean estornadoApesarDaFalha(String pagamentoId) {
        try {
            return estaEstornado(pagamentoId);
        } catch (FalhaDefinitivaCobrancaException ex) {
            return false;
        }
    }

    private boolean estaEstornado(String pagamentoId) {
        return cobrancaGateway.buscarPagamento(pagamentoId).filter(PagamentoExterno::estornado).isPresent();
    }

    private void concluir(String pagamentoId, boolean estornado, String motivoFalha) {
        String osId = pagamentoGateway.buscar(pagamentoId).orElseThrow().getOsId();
        transacao.executar(() -> {
            orcamentoGateway.buscarComTrava(osId);
            Pagamento pagamento = pagamentoGateway.buscar(pagamentoId).orElseThrow();
            if (pagamento.getSituacao() != SituacaoPagamento.ESTORNANDO) {
                return;
            }
            mudarSituacao(pagamento,
                    estornado ? SituacaoPagamento.ESTORNADO : SituacaoPagamento.ESTORNO_FALHOU,
                    estornado ? null : motivoFalha);
            if (!estornado) {
                LOGGER.error("Estorno do pagamento {} falhou e exige tratamento manual: {}", pagamentoId, motivoFalha);
            }
            if (pagamento.isForaDaSaga()) {
                return;
            }
            if (estornado) {
                eventos.pagamentoEstornado(pagamento);
            } else {
                eventos.estornoFalhou(osId, pagamentoId, motivoFalha);
            }
        });
    }

    private void mudarSituacao(Pagamento pagamento, SituacaoPagamento situacao, String motivo) {
        pagamento.setSituacao(situacao);
        pagamento.setMotivo(motivo);
        pagamento.setAtualizadoEm(Instant.now());
        pagamentoGateway.salvar(pagamento);
    }
}
