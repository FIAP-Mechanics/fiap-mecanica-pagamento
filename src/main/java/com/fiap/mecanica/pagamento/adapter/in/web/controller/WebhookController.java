package com.fiap.mecanica.pagamento.adapter.in.web.controller;

import com.fiap.mecanica.pagamento.adapter.in.web.security.AssinaturaWebhook;
import com.fiap.mecanica.pagamento.application.port.in.ConciliarPagamentoUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.regex.Pattern;

@RestController
@RequestMapping("/pagamentos/webhook")
@Tag(name = "Webhook do Mercado Pago")
public class WebhookController {

    private static final Logger LOGGER = LoggerFactory.getLogger(WebhookController.class);
    private static final Pattern ID_DE_PAGAMENTO = Pattern.compile("\\d{1,20}");
    private static final String TIPO_PAGAMENTO = "payment";

    private final AssinaturaWebhook assinaturaWebhook;
    private final ConciliarPagamentoUseCase conciliarPagamento;
    private final TaskExecutor executor;

    public WebhookController(AssinaturaWebhook assinaturaWebhook,
                             ConciliarPagamentoUseCase conciliarPagamento,
                             @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.assinaturaWebhook = assinaturaWebhook;
        this.conciliarPagamento = conciliarPagamento;
        this.executor = executor;
    }

    @PostMapping
    @Operation(summary = "Recebe a notificação de pagamento, validada pelo cabeçalho x-signature")
    public ResponseEntity<Void> receber(
            @RequestHeader(value = "x-signature", required = false) String assinatura,
            @RequestHeader(value = "x-request-id", required = false) String requestId,
            @RequestParam(value = "data.id", required = false) String dataId,
            @RequestParam(value = "type", defaultValue = TIPO_PAGAMENTO) String tipo) {
        if (!assinaturaWebhook.valida(assinatura, requestId, dataId)) {
            LOGGER.warn("Webhook rejeitado: assinatura ausente ou inválida");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        if (TIPO_PAGAMENTO.equals(tipo) && dataId != null && ID_DE_PAGAMENTO.matcher(dataId).matches()) {
            executor.execute(() -> processar(dataId));
        }
        return ResponseEntity.ok().build();
    }

    private void processar(String pagamentoId) {
        try {
            conciliarPagamento.processarNotificacao(pagamentoId);
        } catch (RuntimeException ex) {
            LOGGER.warn("Falha ao processar a notificação do pagamento {}; a consulta periódica fará nova tentativa: {}",
                    pagamentoId, ex.getMessage());
        }
    }
}
