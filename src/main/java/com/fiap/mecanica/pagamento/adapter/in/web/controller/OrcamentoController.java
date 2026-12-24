package com.fiap.mecanica.pagamento.adapter.in.web.controller;

import com.fiap.mecanica.pagamento.adapter.in.web.response.OrcamentoDto;
import com.fiap.mecanica.pagamento.adapter.in.web.security.AcessoOrcamento;
import com.fiap.mecanica.pagamento.application.port.in.ConsultarOrcamentoUseCase;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AllArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/orcamentos")
@AllArgsConstructor
@Tag(name = "Orçamentos")
public class OrcamentoController {

    private final ConsultarOrcamentoUseCase consultarOrcamento;

    @GetMapping("/{osId}")
    @Operation(summary = "Consulta o orçamento, o link e a situação do pagamento de uma ordem de serviço")
    public OrcamentoDto buscar(@PathVariable String osId, Authentication authentication) {
        var resultado = consultarOrcamento.buscar(osId);
        AcessoOrcamento.validarAcesso(resultado.orcamento(), authentication);
        return OrcamentoDto.de(resultado.orcamento(), resultado.pagamento());
    }
}
