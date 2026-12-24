package com.fiap.mecanica.pagamento.adapter.out.notification;

import com.fiap.mecanica.pagamento.application.command.GerarOrcamentoCommand;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class EmailNotificacaoGatewayTest {

    @Test
    void naoDeveEnviarQuandoORemetenteEstiverDesligado() {
        JavaMailSender mailSender = mock(JavaMailSender.class);

        new EmailNotificacaoGateway(mailSender, "skip").enviarOrcamento(
                new GerarOrcamentoCommand.Cliente(1L, "Ana", "ana@example.com"), new Orcamento());

        verifyNoInteractions(mailSender);
    }
}
