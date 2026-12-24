package com.fiap.mecanica.pagamento.suporte;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

public class SimuladorMercadoPago {

    public record Requisicao(String operacao, String caminho, JsonNode corpo, String chave, String autorizacao) {
    }

    private record Falha(String operacao, int status, boolean depoisDoEfeito, AtomicInteger restantes) {
    }

    private final JsonMapper json = JsonMapper.builder().build();
    private final AtomicLong sequencia = new AtomicLong(1000);
    private final Map<String, Map<String, Object>> pagamentos = new ConcurrentHashMap<>();
    private final Map<String, Runnable> ganchos = new ConcurrentHashMap<>();
    private final List<Falha> falhas = new CopyOnWriteArrayList<>();
    private final List<String> estornosEfetivos = new CopyOnWriteArrayList<>();
    private final List<Requisicao> requisicoes = new CopyOnWriteArrayList<>();
    private volatile String statusDoEstorno = "approved";
    private final HttpServer servidor;

    public SimuladorMercadoPago() {
        try {
            servidor = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        servidor.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        servidor.createContext("/", this::atender);
        servidor.start();
    }

    public String url() {
        return "http://localhost:" + servidor.getAddress().getPort();
    }

    public void limpar() {
        pagamentos.clear();
        ganchos.clear();
        falhas.clear();
        estornosEfetivos.clear();
        requisicoes.clear();
        statusDoEstorno = "approved";
    }

    public String pagar(String osId, String status, String valor) {
        return pagar(osId, status, valor, "BRL");
    }

    public String pagar(String osId, String status, String valor, String moeda) {
        String id = String.valueOf(sequencia.incrementAndGet());
        Map<String, Object> pagamento = new ConcurrentHashMap<>();
        pagamento.put("id", Long.valueOf(id));
        pagamento.put("status", status);
        pagamento.put("status_detail", "rejected".equals(status) ? "cc_rejected_insufficient_amount" : "accredited");
        pagamento.put("external_reference", osId);
        pagamento.put("transaction_amount", new BigDecimal(valor));
        pagamento.put("currency_id", moeda);
        if ("approved".equals(status)) {
            pagamento.put("date_approved", "2026-12-24T10:00:00.000-04:00");
        }
        pagamentos.put(id, pagamento);
        return id;
    }

    public void mudarStatus(String pagamentoId, String status) {
        pagamentos.get(pagamentoId).put("status", status);
    }

    public void responderEstornoCom(String status) {
        statusDoEstorno = status;
    }

    public void falhar(String operacao, int status, int vezes) {
        falhas.add(new Falha(operacao, status, false, new AtomicInteger(vezes)));
    }

    public void falharDepoisDoEfeito(String operacao, int status) {
        falhas.add(new Falha(operacao, status, true, new AtomicInteger(1)));
    }

    public void umaVezAntesDeResponder(String operacao, Runnable acao) {
        ganchos.put(operacao, acao);
    }

    public List<Requisicao> requisicoes(String operacao) {
        return requisicoes.stream().filter(r -> r.operacao().equals(operacao)).toList();
    }

    public List<String> estornosEfetivos() {
        return estornosEfetivos;
    }

    private void atender(HttpExchange troca) throws IOException {
        URI uri = troca.getRequestURI();
        String operacao = operacao(troca.getRequestMethod(), uri.getPath());
        byte[] corpo = troca.getRequestBody().readAllBytes();
        requisicoes.add(new Requisicao(operacao, uri.toString(), corpo.length == 0 ? null : json.readTree(corpo),
                troca.getRequestHeaders().getFirst("X-Idempotency-Key"),
                troca.getRequestHeaders().getFirst("Authorization")));

        Falha falha = falhas.stream()
                .filter(f -> f.operacao().equals(operacao) && f.restantes().getAndDecrement() > 0)
                .findFirst().orElse(null);
        if (falha != null && !falha.depoisDoEfeito()) {
            responder(troca, falha.status(), Map.of("message", "falha simulada"));
            return;
        }
        Map<String, Object> resposta = executar(operacao, uri);
        Runnable gancho = ganchos.remove(operacao);
        if (gancho != null) {
            gancho.run();
        }
        if (falha != null) {
            responder(troca, falha.status(), Map.of("message", "falha simulada"));
        } else {
            responder(troca, resposta == null ? 404 : 200, resposta == null ? Map.of() : resposta);
        }
    }

    private static String operacao(String metodo, String caminho) {
        if (caminho.startsWith("/checkout/preferences")) {
            return metodo.equals("POST") ? "criar-preferencia" : "atualizar-preferencia";
        }
        if (caminho.endsWith("/refunds")) {
            return "estornar";
        }
        return caminho.endsWith("/search") ? "buscar" : "consultar";
    }

    private Map<String, Object> executar(String operacao, URI uri) {
        return switch (operacao) {
            case "criar-preferencia" -> {
                String id = "pref-" + sequencia.incrementAndGet();
                yield Map.of("id", id, "init_point", "https://pagar.example/" + id);
            }
            case "buscar" -> {
                String osId = uri.getQuery().replaceAll(".*external_reference=", "");
                List<Map<String, Object>> achados = new ArrayList<>();
                pagamentos.values().stream().filter(p -> osId.equals(p.get("external_reference")))
                        .forEach(p -> achados.add(new LinkedHashMap<>(p)));
                yield Map.of("results", achados);
            }
            case "consultar" -> pagamentos.get(uri.getPath().replaceAll(".*/", ""));
            case "estornar" -> estornar(uri.getPath().split("/")[3]);
            default -> Map.of();
        };
    }

    private synchronized Map<String, Object> estornar(String id) {
        if (statusDoEstorno.equals("approved") && "approved".equals(pagamentos.get(id).get("status"))) {
            estornosEfetivos.add(id);
            mudarStatus(id, "refunded");
        }
        return Map.of("id", 1, "status", statusDoEstorno);
    }

    private void responder(HttpExchange troca, int status, Map<String, Object> corpo) throws IOException {
        byte[] bytes = json.writeValueAsBytes(corpo);
        troca.getResponseHeaders().add("Content-Type", "application/json");
        troca.sendResponseHeaders(status, bytes.length);
        troca.getResponseBody().write(bytes);
        troca.close();
    }
}
