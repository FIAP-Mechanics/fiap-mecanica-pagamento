package com.fiap.mecanica.pagamento.adapter.in.web.error;

import com.fiap.mecanica.pagamento.exception.EntidadeNaoEncontradaException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.List;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(EntidadeNaoEncontradaException.class)
    public ResponseEntity<RespostaErro> handleNotFound(EntidadeNaoEncontradaException ex) {
        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .body(new RespostaErro(
                        List.of(new ErroDetalhe(CodigoErro.ENTIDADE_NAO_ENCONTRADA.getCodigo(), ex.getMessage()))
                ));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<RespostaErro> handleGeneric(Exception ex) {
        LOGGER.error("Erro interno da aplicação", ex);
        return ResponseEntity
                .status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new RespostaErro(
                        List.of(new ErroDetalhe(CodigoErro.ERRO_INTERNO.getCodigo(), "Ocorreu um erro interno na aplicação."))
                ));
    }
}
