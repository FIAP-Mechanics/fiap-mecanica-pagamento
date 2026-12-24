package com.fiap.mecanica.pagamento.application.usecase;

import com.fiap.mecanica.pagamento.application.command.GerarOrcamentoCommand;
import com.fiap.mecanica.pagamento.application.port.in.GerarOrcamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway.Preferencia;
import com.fiap.mecanica.pagamento.application.port.out.MensagemProcessadaGateway;
import com.fiap.mecanica.pagamento.application.port.out.NotificacaoGateway;
import com.fiap.mecanica.pagamento.application.port.out.OrcamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.TransacaoGateway;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import com.fiap.mecanica.pagamento.exception.FalhaDefinitivaCobrancaException;
import lombok.AllArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Optional;
import java.util.UUID;

@AllArgsConstructor
public class GerarOrcamentoInteractor implements GerarOrcamentoUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(GerarOrcamentoInteractor.class);

    private final TransacaoGateway transacao;
    private final MensagemProcessadaGateway mensagens;
    private final OrcamentoGateway orcamentoGateway;
    private final CobrancaGateway cobrancaGateway;
    private final NotificacaoGateway notificacaoGateway;
    private final PublicadorEventos eventos;

    @Override
    public void executar(UUID mensagemId, GerarOrcamentoCommand comando) {
        Optional<Orcamento> aGerar = transacao.executar(() -> iniciar(mensagemId, comando));
        if (aGerar.isEmpty()) {
            return;
        }

        Orcamento orcamento = aGerar.get();
        Preferencia preferencia = null;
        String motivoFalha = null;
        try {
            preferencia = cobrancaGateway.criarPreferencia(orcamento);
        } catch (FalhaDefinitivaCobrancaException ex) {
            motivoFalha = ex.getMessage();
        }
        concluir(mensagemId, comando, preferencia, motivoFalha);
    }

    private Optional<Orcamento> iniciar(UUID mensagemId, GerarOrcamentoCommand comando) {
        if (mensagens.jaProcessada(mensagemId)) {
            return Optional.empty();
        }
        Orcamento orcamento = orcamentoGateway.buscarComTrava(comando.osId())
                .orElseGet(() -> criar(comando));
        if (orcamento.getSituacao() == SituacaoOrcamento.GERANDO) {
            return Optional.of(orcamento);
        }
        publicarResultado(orcamento);
        mensagens.registrar(mensagemId);
        return Optional.empty();
    }

    private Orcamento criar(GerarOrcamentoCommand comando) {
        Orcamento orcamento = Orcamento.novo(
                comando.osId(), comando.cliente().id(), comando.itens(), comando.expiraEm());
        if (orcamento.semValor()) {
            orcamento.falhar("Orçamento sem valor a cobrar");
        }
        orcamentoGateway.salvar(orcamento);
        return orcamento;
    }

    private void concluir(UUID mensagemId, GerarOrcamentoCommand comando, Preferencia preferencia, String motivoFalha) {
        Orcamento atual = transacao.executar(() -> {
            Orcamento orcamento = orcamentoGateway.buscarComTrava(comando.osId()).orElseThrow();
            if (orcamento.getSituacao() == SituacaoOrcamento.GERANDO) {
                if (preferencia == null) {
                    orcamento.falhar(motivoFalha);
                } else {
                    orcamento.registrarCobranca(preferencia.id(), preferencia.link());
                }
                orcamentoGateway.salvar(orcamento);
                publicarResultado(orcamento);
            }
            mensagens.registrar(mensagemId);
            return orcamento;
        });

        if (preferencia == null) {
            return;
        }
        if (preferencia.id().equals(atual.getPreferenciaId())) {
            notificacaoGateway.enviarOrcamento(comando.cliente(), atual);
        } else {
            expirarPreferenciaDescartada(preferencia.id());
        }
    }

    private void expirarPreferenciaDescartada(String preferenciaId) {
        try {
            cobrancaGateway.expirarPreferencia(preferenciaId);
        } catch (RuntimeException ex) {
            LOGGER.warn("Não foi possível expirar a preferência descartada {}: {}", preferenciaId, ex.getMessage());
        }
    }

    private void publicarResultado(Orcamento orcamento) {
        switch (orcamento.getSituacao()) {
            case FALHOU -> eventos.orcamentoFalhou(orcamento);
            case CANCELADO -> LOGGER.warn("Comando de gerar orçamento descartado: cobrança já cancelada");
            default -> eventos.orcamentoEnviado(orcamento);
        }
    }
}
