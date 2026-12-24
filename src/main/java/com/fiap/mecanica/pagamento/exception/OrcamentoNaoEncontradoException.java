package com.fiap.mecanica.pagamento.exception;

public class OrcamentoNaoEncontradoException extends EntidadeNaoEncontradaException {
    public OrcamentoNaoEncontradoException(String osId) {
        super("Orçamento não encontrado para a ordem de serviço: " + osId);
    }
}
