package com.fiap.mecanica.pagamento.adapter.out.mercadopago;

import com.fiap.mecanica.pagamento.application.port.out.CobrancaGateway;
import com.fiap.mecanica.pagamento.domain.Orcamento;
import com.fiap.mecanica.pagamento.exception.FalhaDefinitivaCobrancaException;
import com.fiap.mecanica.pagamento.exception.FalhaTemporariaCobrancaException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.annotation.JsonNaming;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

@Component
public class MercadoPagoGateway implements CobrancaGateway {

    private static final DateTimeFormatter FORMATO_DATA = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSxxx");
    private static final Set<Integer> STATUS_TEMPORARIOS = Set.of(408, 409, 425, 429);

    private final RestClient restClient;
    private final String notificationUrl;

    public MercadoPagoGateway(RestClient.Builder builder,
                              @Value("${mercadopago.base-url}") String baseUrl,
                              @Value("${mercadopago.access-token}") String accessToken,
                              @Value("${mercadopago.notification-url}") String notificationUrl) {
        this.restClient = builder.baseUrl(baseUrl)
                .defaultHeaders(headers -> headers.setBearerAuth(accessToken))
                .bufferContent((uri, metodo) -> true)
                .build();
        this.notificationUrl = notificationUrl;
    }

    @Override
    public Preferencia criarPreferencia(Orcamento orcamento) {
        String prazo = formatar(orcamento.getExpiraEm());
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("items", List.of(Map.of(
                "title", "Ordem de serviço da oficina mecânica",
                "quantity", 1,
                "currency_id", Orcamento.MOEDA,
                "unit_price", orcamento.getValorTotal())));
        corpo.put("external_reference", orcamento.getOsId());
        corpo.put("expires", true);
        corpo.put("expiration_date_from", formatar(Instant.now()));
        corpo.put("expiration_date_to", prazo);
        corpo.put("date_of_expiration", prazo);
        if (!notificationUrl.isBlank()) {
            corpo.put("notification_url", notificationUrl);
        }

        RespostaPreferencia resposta = chamar("criar a cobrança", () -> restClient.post()
                .uri("/checkout/preferences")
                .contentType(MediaType.APPLICATION_JSON)
                .body(corpo)
                .retrieve()
                .body(RespostaPreferencia.class));
        if (resposta == null || resposta.id() == null || resposta.initPoint() == null) {
            throw new FalhaDefinitivaCobrancaException("Mercado Pago não devolveu o link de pagamento");
        }
        return new Preferencia(resposta.id(), resposta.initPoint());
    }

    @Override
    public void expirarPreferencia(String preferenciaId) {
        chamar("expirar a cobrança", () -> restClient.put()
                .uri("/checkout/preferences/{id}", preferenciaId)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("expires", true, "expiration_date_to", formatar(Instant.now())))
                .retrieve()
                .toBodilessEntity());
    }

    @Override
    public Optional<PagamentoExterno> buscarPagamento(String pagamentoId) {
        return chamar("consultar o pagamento", () -> {
            try {
                return Optional.ofNullable(restClient.get()
                                .uri("/v1/payments/{id}", pagamentoId)
                                .retrieve()
                                .body(RespostaPagamento.class))
                        .map(RespostaPagamento::paraPagamentoExterno);
            } catch (HttpClientErrorException.NotFound ex) {
                return Optional.empty();
            }
        });
    }

    @Override
    public List<PagamentoExterno> buscarPagamentosDaOrdemServico(String osId) {
        RespostaBusca resposta = chamar("consultar os pagamentos", () -> restClient.get()
                .uri("/v1/payments/search?sort=date_created&criteria=desc&external_reference={osId}", osId)
                .retrieve()
                .body(RespostaBusca.class));
        if (resposta == null || resposta.results() == null) {
            throw new FalhaTemporariaCobrancaException("Mercado Pago devolveu uma busca de pagamentos sem resultados");
        }
        return resposta.results().stream().map(RespostaPagamento::paraPagamentoExterno).toList();
    }

    @Override
    public SituacaoEstorno estornar(String pagamentoId) {
        RespostaEstorno resposta = chamar("estornar o pagamento", () -> restClient.post()
                .uri("/v1/payments/{id}/refunds", pagamentoId)
                .header("X-Idempotency-Key", chaveDoEstorno(pagamentoId))
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of())
                .retrieve()
                .body(RespostaEstorno.class));
        String status = resposta == null || resposta.status() == null ? "" : resposta.status();
        return switch (status) {
            case "approved" -> SituacaoEstorno.CONCLUIDO;
            case "rejected", "cancelled" -> throw new FalhaDefinitivaCobrancaException("Mercado Pago recusou o estorno");
            default -> SituacaoEstorno.EM_PROCESSAMENTO;
        };
    }

    private static String chaveDoEstorno(String pagamentoId) {
        return UUID.nameUUIDFromBytes(("estorno-total:" + pagamentoId).getBytes(StandardCharsets.UTF_8)).toString();
    }

    private static <T> T chamar(String operacao, Supplier<T> chamada) {
        try {
            return chamada.get();
        } catch (RestClientResponseException ex) {
            String mensagem = "Mercado Pago respondeu %d ao %s".formatted(ex.getStatusCode().value(), operacao);
            if (temporaria(ex.getStatusCode())) {
                throw new FalhaTemporariaCobrancaException(mensagem);
            }
            throw new FalhaDefinitivaCobrancaException(mensagem);
        } catch (RestClientException ex) {
            throw new FalhaTemporariaCobrancaException("Sem resposta válida do Mercado Pago ao " + operacao);
        }
    }

    private static boolean temporaria(HttpStatusCode status) {
        return status.is5xxServerError() || STATUS_TEMPORARIOS.contains(status.value());
    }

    private static String formatar(Instant instante) {
        return FORMATO_DATA.format(instante.atOffset(ZoneOffset.UTC));
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record RespostaPreferencia(String id, String initPoint) {
    }

    record RespostaBusca(List<RespostaPagamento> results) {
    }

    record RespostaEstorno(String status) {
    }

    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    record RespostaPagamento(
            String id,
            String status,
            String statusDetail,
            String externalReference,
            BigDecimal transactionAmount,
            String currencyId,
            OffsetDateTime dateApproved
    ) {
        PagamentoExterno paraPagamentoExterno() {
            return new PagamentoExterno(id, status, statusDetail, externalReference, transactionAmount, currencyId,
                    dateApproved == null ? null : dateApproved.toInstant());
        }
    }
}
