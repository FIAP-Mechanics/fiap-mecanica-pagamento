package com.fiap.mecanica.pagamento.adapter.in.scheduling;

import com.fiap.mecanica.pagamento.application.port.in.ConciliarPagamentoUseCase;
import com.fiap.mecanica.pagamento.application.port.in.EstornarPagamentoUseCase;
import lombok.AllArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@AllArgsConstructor
public class ConsultaPagamentosJob {

    private final ConciliarPagamentoUseCase conciliarPagamento;
    private final EstornarPagamentoUseCase estornarPagamento;

    @Scheduled(fixedDelayString = "${pagamento.consulta-intervalo}", initialDelayString = "${pagamento.consulta-intervalo}")
    public void executar() {
        conciliarPagamento.consultarCobrancas();
        estornarPagamento.retomarPendentes();
    }
}
