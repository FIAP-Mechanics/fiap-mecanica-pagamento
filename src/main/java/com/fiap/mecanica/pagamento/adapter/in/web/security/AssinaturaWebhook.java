package com.fiap.mecanica.pagamento.adapter.in.web.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;

@Component
public class AssinaturaWebhook {

    private static final Logger LOGGER = LoggerFactory.getLogger(AssinaturaWebhook.class);
    private static final String ALGORITMO = "HmacSHA256";

    private final String segredo;

    public AssinaturaWebhook(@Value("${mercadopago.webhook-secret}") String segredo) {
        this.segredo = segredo;
    }

    public boolean valida(String assinatura, String requestId, String dataId) {
        if (segredo.isBlank()) {
            LOGGER.warn("Webhook rejeitado: MERCADOPAGO_WEBHOOK_SECRET não configurado");
            return false;
        }
        String ts = parte(assinatura, "ts");
        String recebida = parte(assinatura, "v1");
        if (ts == null || recebida == null) {
            return false;
        }
        String manifesto = campo("id", dataId == null ? null : dataId.toLowerCase(Locale.ROOT))
                + campo("request-id", requestId)
                + campo("ts", ts);
        return MessageDigest.isEqual(
                hmac(manifesto).getBytes(StandardCharsets.UTF_8),
                recebida.getBytes(StandardCharsets.UTF_8));
    }

    private static String parte(String assinatura, String nome) {
        if (assinatura == null) {
            return null;
        }
        for (String parte : assinatura.split(",")) {
            String[] chaveValor = parte.split("=", 2);
            if (chaveValor.length == 2 && chaveValor[0].trim().equals(nome)) {
                return chaveValor[1].trim();
            }
        }
        return null;
    }

    private static String campo(String nome, String valor) {
        return valor == null || valor.isBlank() ? "" : nome + ":" + valor + ";";
    }

    private String hmac(String texto) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO);
            mac.init(new SecretKeySpec(segredo.getBytes(StandardCharsets.UTF_8), ALGORITMO));
            return HexFormat.of().formatHex(mac.doFinal(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 indisponível", ex);
        }
    }
}
