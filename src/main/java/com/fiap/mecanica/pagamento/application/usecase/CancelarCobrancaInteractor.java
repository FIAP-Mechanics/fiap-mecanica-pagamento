package com.fiap.mecanica.pagamento.application.usecase;

import com.fiap.mecanica.pagamento.application.port.in.CancelarCobrancaUseCase;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway.PagamentoExterno;
import com.fiap.mecanica.pagamento.application.port.out.MensagemProcessadaGateway;
import com.fiap.mecanica.pagamento.application.port.out.OrcamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.PagamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.TransacaoGateway;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import lombok.AllArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@AllArgsConstructor
public class CancelarCobrancaInteractor implements CancelarCobrancaUseCase {

    private static final Logger LOGGER = LoggerFactory.getLogger(CancelarCobrancaInteractor.class);

    private final TransacaoGateway transacao;
    private final MensagemProcessadaGateway mensagens;
    private final OrcamentoGateway orcamentoGateway;
    private final PagamentoGateway pagamentoGateway;
    private final CobrancaGateway cobrancaGateway;
    private final ConfirmadorPagamento confirmador;
    private final PublicadorEventos eventos;

    @Override
    public void executar(UUID mensagemId, String osId) {
        Optional<Orcamento> aCancelar = transacao.executar(() -> iniciar(mensagemId, osId));
        if (aCancelar.isEmpty()) {
            return;
        }

        impedirNovosPagamentos(aCancelar.get());
        List<PagamentoExterno> pagamentos = cobrancaGateway.buscarPagamentosDaOrdemServico(osId);

        transacao.executar(() -> {
            Orcamento orcamento = orcamentoGateway.buscarComTrava(osId).orElseThrow();
            concluir(orcamento, pagamentos);
            mensagens.registrar(mensagemId);
        });
    }

    private Optional<Orcamento> iniciar(UUID mensagemId, String osId) {
        if (mensagens.jaProcessada(mensagemId)) {
            return Optional.empty();
        }
        Orcamento orcamento = orcamentoGateway.buscarComTrava(osId).orElseGet(() -> {
            Orcamento cancelado = Orcamento.canceladoAntesDeGerar(osId);
            orcamentoGateway.salvar(cancelado);
            return cancelado;
        });
        if (orcamento.cancelavel()) {
            return Optional.of(orcamento);
        }
        responderSituacaoFinal(orcamento);
        mensagens.registrar(mensagemId);
        return Optional.empty();
    }

    private void impedirNovosPagamentos(Orcamento orcamento) {
        if (orcamento.getPreferenciaId() == null) {
            return;
        }
        try {
            cobrancaGateway.expirarPreferencia(orcamento.getPreferenciaId());
        } catch (RuntimeException ex) {
            LOGGER.warn("Não foi possível expirar o link de pagamento: {}", ex.getMessage());
        }
    }

    private void concluir(Orcamento orcamento, List<PagamentoExterno> pagamentos) {
        if (!orcamento.cancelavel()) {
            responderSituacaoFinal(orcamento);
            return;
        }
        Optional<PagamentoExterno> aprovado = pagamentos.stream()
                .filter(PagamentoExterno::aprovado)
                .filter(p -> orcamento.quitadoPor(p.osId(), p.valor(), p.moeda()))
                .findFirst();
        if (aprovado.isPresent()) {
            confirmador.confirmar(orcamento, aprovado.get());
            return;
        }
        orcamento.setSituacao(SituacaoOrcamento.CANCELADO);
        orcamentoGateway.salvar(orcamento);
        eventos.cobrancaCancelada(orcamento.getOsId());
    }

    private void responderSituacaoFinal(Orcamento orcamento) {
        if (orcamento.getSituacao() == SituacaoOrcamento.PAGO) {
            eventos.pagamentoConfirmado(pagamentoGateway.buscar(orcamento.getPagamentoId()).orElseThrow());
        } else {
            eventos.cobrancaCancelada(orcamento.getOsId());
        }
    }
}
