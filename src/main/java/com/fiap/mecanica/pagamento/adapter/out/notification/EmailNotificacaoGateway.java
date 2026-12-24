package com.fiap.mecanica.pagamento.adapter.out.notification;

import com.fiap.mecanica.pagamento.application.command.GerarOrcamentoCommand;
import com.fiap.mecanica.pagamento.application.port.out.NotificacaoGateway;
import com.fiap.mecanica.pagamento.domain.ItemOrcamento;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.stream.Collectors;

@Component
public class EmailNotificacaoGateway implements NotificacaoGateway {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailNotificacaoGateway.class);
    private static final Locale BRASIL = Locale.of("pt", "BR");
    private static final DateTimeFormatter FORMATO_PRAZO = DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm")
            .withZone(ZoneId.of("America/Sao_Paulo"));
    private static final String TEXTO = """
            Olá, %s!

            O orçamento da sua ordem de serviço %s está pronto:

            %s

            Total: %s

            Para aprovar o serviço, faça o pagamento até %s (horário de Brasília):
            %s

            Sem o pagamento nesse prazo, a ordem de serviço será cancelada.
            """;

    private final JavaMailSender mailSender;
    private final String remetente;

    public EmailNotificacaoGateway(JavaMailSender mailSender,
                                   @Value("${notificacao.email-remetente}") String remetente) {
        this.mailSender = mailSender;
        this.remetente = remetente;
    }

    @Override
    public void enviarOrcamento(GerarOrcamentoCommand.Cliente cliente, Orcamento orcamento) {
        if (remetente.equals("skip")) {
            return;
        }
        try {
            SimpleMailMessage mensagem = new SimpleMailMessage();
            mensagem.setFrom(remetente);
            mensagem.setTo(cliente.email());
            mensagem.setSubject("Orçamento da sua ordem de serviço");
            mensagem.setText(TEXTO.formatted(
                    cliente.nome(),
                    orcamento.getOsId(),
                    orcamento.getItens().stream().map(EmailNotificacaoGateway::linha).collect(Collectors.joining("\n")),
                    moeda(orcamento.getValorTotal()),
                    FORMATO_PRAZO.format(orcamento.getExpiraEm()),
                    orcamento.getLinkPagamento()));
            mailSender.send(mensagem);
        } catch (RuntimeException ex) {
            LOGGER.error("Falha ao enviar o orçamento por e-mail: {}", ex.getClass().getSimpleName());
        }
    }

    private static String linha(ItemOrcamento item) {
        return "- %dx %s: %s".formatted(item.quantidade(), item.nome(), moeda(item.subtotal()));
    }

    private static String moeda(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(BRASIL).format(valor);
    }
}
