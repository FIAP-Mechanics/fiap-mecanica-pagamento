package com.fiap.mecanica.pagamento.application.port.in;

public interface ConciliarPagamentoUseCase {
    void processarNotificacao(String pagamentoId);

    void consultarCobrancas();
}
