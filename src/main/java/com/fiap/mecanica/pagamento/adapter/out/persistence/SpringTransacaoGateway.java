package com.fiap.mecanica.pagamento.adapter.out.persistence;

import com.fiap.mecanica.pagamento.application.port.out.TransacaoGateway;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.function.Supplier;

@Component
@AllArgsConstructor
public class SpringTransacaoGateway implements TransacaoGateway {

    private final TransactionTemplate transactionTemplate;

    @Override
    public <T> T executar(Supplier<T> acao) {
        return transactionTemplate.execute(status -> acao.get());
    }
}
