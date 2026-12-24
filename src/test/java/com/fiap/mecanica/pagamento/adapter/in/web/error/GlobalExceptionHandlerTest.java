package com.fiap.mecanica.pagamento.adapter.in.web.error;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    @Test
    void naoDeveExporDetalhesDeErroInterno() {
        var resposta = new GlobalExceptionHandler().handleGeneric(new IllegalStateException("detalhe"));

        assertThat(resposta.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(resposta.getBody().erros().getFirst().descricao()).isEqualTo("Ocorreu um erro interno na aplicação.");
    }
}
