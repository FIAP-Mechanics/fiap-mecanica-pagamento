package com.fiap.mecanica.pagamento.adapter.in.web.security;

import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.exception.OrcamentoNaoEncontradoException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Set;

public final class AcessoOrcamento {

    private static final Set<String> PAPEIS_FUNCIONARIO = Set.of("ROLE_ADMIN", "ROLE_ATENDENTE", "ROLE_MECANICO");
    private static final String CLAIM_CLIENTE_ID = "cliente_id";

    private AcessoOrcamento() {
    }

    public static void validarAcesso(Orcamento orcamento, Authentication authentication) {
        if (ehFuncionario(authentication)) {
            return;
        }
        Long clienteId = clienteIdDe(authentication);
        if (clienteId == null || !clienteId.equals(orcamento.getClienteId())) {
            throw new OrcamentoNaoEncontradoException(orcamento.getOsId());
        }
    }

    private static Long clienteIdDe(Authentication authentication) {
        if (authentication.getPrincipal() instanceof Jwt jwt && jwt.getClaim(CLAIM_CLIENTE_ID) instanceof Number numero) {
            return numero.longValue();
        }
        return null;
    }

    private static boolean ehFuncionario(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(PAPEIS_FUNCIONARIO::contains);
    }
}
