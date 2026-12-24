package com.fiap.mecanica.pagamento.infrastructure.configuration;

import com.fiap.mecanica.pagamento.application.port.in.CancelarCobrancaUseCase;
import com.fiap.mecanica.pagamento.application.port.in.ConciliarPagamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.in.ConsultarOrcamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.in.GerarOrcamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway;
import com.fiap.mecanica.pagamento.application.port.out.EventoGateway;
import com.fiap.mecanica.pagamento.application.port.out.MensagemProcessadaGateway;
import com.fiap.mecanica.pagamento.application.port.out.NotificacaoGateway;
import com.fiap.mecanica.pagamento.application.port.out.OrcamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.PagamentoGateway;
import com.fiap.mecanica.pagamento.application.port.out.TransacaoGateway;
import com.fiap.mecanica.pagamento.application.usecase.CancelarCobrancaInteractor;
import com.fiap.mecanica.pagamento.application.usecase.ConciliarPagamentoInteractor;
import com.fiap.mecanica.pagamento.application.usecase.ConfirmadorPagamento;
import com.fiap.mecanica.pagamento.application.usecase.ConsultarOrcamentoInteractor;
import com.fiap.mecanica.pagamento.application.usecase.EstornarPagamentoInteractor;
import com.fiap.mecanica.pagamento.application.usecase.GerarOrcamentoInteractor;
import com.fiap.mecanica.pagamento.application.usecase.PublicadorEventos;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Duration;

@Configuration
@EnableScheduling
public class ApplicationConfiguration {

    @Bean
    public PublicadorEventos publicadorEventos(EventoGateway eventoGateway) {
        return new PublicadorEventos(eventoGateway);
    }

    @Bean
    public ConfirmadorPagamento confirmadorPagamento(OrcamentoGateway orcamentoGateway,
                                                     PagamentoGateway pagamentoGateway,
                                                     PublicadorEventos eventos) {
        return new ConfirmadorPagamento(orcamentoGateway, pagamentoGateway, eventos);
    }

    @Bean
    public GerarOrcamentoUseCase gerarOrcamentoUseCase(TransacaoGateway transacao,
                                                       MensagemProcessadaGateway mensagens,
                                                       OrcamentoGateway orcamentoGateway,
                                                       CobrancaGateway cobrancaGateway,
                                                       NotificacaoGateway notificacaoGateway,
                                                       PublicadorEventos eventos) {
        return new GerarOrcamentoInteractor(
                transacao, mensagens, orcamentoGateway, cobrancaGateway, notificacaoGateway, eventos);
    }

    @Bean
    public CancelarCobrancaUseCase cancelarCobrancaUseCase(TransacaoGateway transacao,
                                                           MensagemProcessadaGateway mensagens,
                                                           OrcamentoGateway orcamentoGateway,
                                                           PagamentoGateway pagamentoGateway,
                                                           CobrancaGateway cobrancaGateway,
                                                           ConfirmadorPagamento confirmador,
                                                           PublicadorEventos eventos) {
        return new CancelarCobrancaInteractor(
                transacao, mensagens, orcamentoGateway, pagamentoGateway, cobrancaGateway, confirmador, eventos);
    }

    @Bean
    public EstornarPagamentoInteractor estornarPagamentoUseCase(TransacaoGateway transacao,
                                                                MensagemProcessadaGateway mensagens,
                                                                OrcamentoGateway orcamentoGateway,
                                                                PagamentoGateway pagamentoGateway,
                                                                CobrancaGateway cobrancaGateway,
                                                                PublicadorEventos eventos,
                                                                @Value("${pagamento.estorno-retomada}") Duration retomada) {
        return new EstornarPagamentoInteractor(
                transacao, mensagens, orcamentoGateway, pagamentoGateway, cobrancaGateway, eventos, retomada);
    }

    @Bean
    public ConciliarPagamentoUseCase conciliarPagamentoUseCase(TransacaoGateway transacao,
                                                               OrcamentoGateway orcamentoGateway,
                                                               PagamentoGateway pagamentoGateway,
                                                               CobrancaGateway cobrancaGateway,
                                                               EstornarPagamentoInteractor estorno,
                                                               ConfirmadorPagamento confirmador,
                                                               PublicadorEventos eventos,
                                                               @Value("${pagamento.acompanhamento-cancelados}") Duration acompanhamento) {
        return new ConciliarPagamentoInteractor(transacao, orcamentoGateway, pagamentoGateway, cobrancaGateway,
                estorno, confirmador, eventos, acompanhamento);
    }

    @Bean
    public ConsultarOrcamentoUseCase consultarOrcamentoUseCase(OrcamentoGateway orcamentoGateway,
                                                               PagamentoGateway pagamentoGateway) {
        return new ConsultarOrcamentoInteractor(orcamentoGateway, pagamentoGateway);
    }
}
