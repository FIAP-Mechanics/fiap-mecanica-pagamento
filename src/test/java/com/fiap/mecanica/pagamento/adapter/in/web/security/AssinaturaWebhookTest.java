package com.fiap.mecanica.pagamento.adapter.in.web.security;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class AssinaturaWebhookTest {

    // Valores calculados fora do código: printf 'id:abc1;request-id:r-1;ts:1704908010;' | openssl dgst -sha256 -hmac segredo
    private static final String COMPLETA = "ts=1704908010, v1=a5e34ab44a7a06b1eded69d43f46f6ab74dd424edd014ea3a5b45b4325c23810";
    private static final String SO_TS = "ts=1704908010,v1=0e063b416c594b757287d0563238795f1a413efddcf926c35ea8118321821062";

    private final AssinaturaWebhook assinatura = new AssinaturaWebhook("segredo");

    @Test
    void deveAceitarAssinaturaComIdEmMaiusculas() {
        assertThat(assinatura.valida(COMPLETA, "r-1", "ABC1")).isTrue();
    }

    @Test
    void deveOmitirDoTextoAssinadoOsValoresAusentes() {
        assertThat(assinatura.valida(SO_TS, null, null)).isTrue();
        assertThat(assinatura.valida(SO_TS, " ", "")).isTrue();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "lixo", "ts=1", "v1=abc", "ts=1,v1=abc"})
    void deveRejeitarCabecalhoIncompletoOuIncorreto(String cabecalho) {
        assertThat(assinatura.valida(cabecalho, "r-1", "abc1")).isFalse();
    }

    @Test
    void deveRejeitarTudoSemSegredoConfigurado() {
        assertThat(new AssinaturaWebhook("").valida(COMPLETA, "r-1", "abc1")).isFalse();
    }
}
