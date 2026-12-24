package com.fiap.mecanica.pagamento.infrastructure.configuration;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityConfigurationJwtSecretTest {

    @ParameterizedTest
    @ValueSource(strings = {"muito-curta", "   "})
    void deveRejeitarSecretJwtFraca(String segredo) {
        SecurityConfiguration config = new SecurityConfiguration();

        assertThatThrownBy(() -> config.jwtDecoder(segredo))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("JWT_SECRET deve ter pelo menos 32 bytes.");
    }
}
