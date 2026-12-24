package com.fiap.mecanica.pagamento.suporte;

import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository.MensagemProcessadaSpringDataRepository;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository.OrcamentoSpringDataRepository;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository.OutboxSpringDataRepository;
import com.fiap.mecanica.pagamento.adapter.out.persistence.jpa.repository.PagamentoSpringDataRepository;
import com.fiap.mecanica.pagamento.domain.SituacaoOrcamento;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegracaoTest {

    public record Evento(String tipo, JsonNode conteudo, Map<String, Object> cabecalhos) {
        public JsonNode dados() {
            return conteudo.get("dados");
        }
    }

    protected static final String FILA_EVENTOS = "atendimento.eventos";
    protected static final String FILA_ERROS = "pagamento.comandos.dlq";
    protected static final SimuladorMercadoPago MERCADO_PAGO = new SimuladorMercadoPago();

    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");
    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4-management-alpine");

    private static final List<Evento> RECEBIDOS = new CopyOnWriteArrayList<>();

    static {
        POSTGRES.start();
        RABBIT.start();
    }

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registro) {
        registro.add("mercadopago.base-url", MERCADO_PAGO::url);
    }

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected RabbitTemplate rabbitTemplate;
    @Autowired
    protected RabbitAdmin rabbitAdmin;
    @Autowired
    protected JsonMapper jsonMapper;
    @Autowired
    protected OrcamentoSpringDataRepository orcamentos;
    @Autowired
    protected PagamentoSpringDataRepository pagamentos;
    @Autowired
    protected OutboxSpringDataRepository outbox;
    @Autowired
    protected MensagemProcessadaSpringDataRepository processadas;
    @MockitoBean
    protected JavaMailSender mailSender;

    protected String osId;

    @BeforeEach
    void prepararCenario() {
        orcamentos.deleteAll();
        MERCADO_PAGO.limpar();
        rabbitAdmin.declareQueue(new Queue(FILA_EVENTOS));
        ligarFilaDeEventos();
        rabbitAdmin.purgeQueue(FILA_ERROS);
        osId = UUID.randomUUID().toString();
    }

    protected void ligarFilaDeEventos() {
        rabbitAdmin.declareBinding(new Binding(
                FILA_EVENTOS, Binding.DestinationType.QUEUE, "mecanica.eventos", "#", null));
    }

    protected UUID enviar(String tipo, String dados) {
        UUID id = UUID.randomUUID();
        enviar(id, tipo, dados);
        return id;
    }

    protected void enviar(UUID id, String tipo, String dados) {
        enviarTexto(tipo, """
                {"id":"%s","tipo":"%s","versao":1,"osId":"%s","ocorridoEm":"2026-12-24T14:30:00Z","dados":%s,"novo":1}"""
                .formatted(id, tipo, osId, dados));
    }

    protected void enviarTexto(String tipo, String corpo) {
        rabbitTemplate.send("mecanica.comandos", tipo, MessageBuilder
                .withBody(corpo.getBytes(StandardCharsets.UTF_8))
                .setHeader("X-Request-ID", "req-" + osId)
                .setHeader("traceparent", "00-0af7651916cd43dd8448eb211c80319c-b7ad6b7169203331-01")
                .build());
    }

    protected UUID enviarEAguardar(String tipo, String dados) {
        UUID id = enviar(tipo, dados);
        aguardarProcessada(id);
        return id;
    }

    protected void aguardarProcessada(UUID id) {
        await().atMost(Duration.ofSeconds(15)).until(() -> processadas.existsById(id));
    }

    protected static String dadosDoOrcamento() {
        return """
                {"cliente":{"id":7,"nome":"Ana","email":"ana@example.com"},
                 "servicos":[{"servicoId":1,"nome":"Troca de óleo","valorUnitario":100.10,"quantidade":1},
                             {"servicoId":1,"nome":"Troca de óleo","valorUnitario":999,"quantidade":1}],
                 "insumos":[{"insumoId":"abc","nome":"Filtro","precoUnitario":49.90,"quantidade":2}],
                 "expiraEm":"2099-01-01T12:00:00Z"}""";
    }

    protected void gerarOrcamento() {
        enviarEAguardar("pagamento.gerar-orcamento", dadosDoOrcamento());
        assertThat(situacao()).isEqualTo(SituacaoOrcamento.AGUARDANDO_PAGAMENTO);
    }

    protected void cancelar() {
        enviarEAguardar("pagamento.cancelar-cobranca", "{\"motivo\":\"ORCAMENTO_RECUSADO\"}");
    }

    protected SituacaoOrcamento situacao() {
        return orcamentos.findById(osId).orElseThrow().getSituacao();
    }

    protected List<String> tiposPublicados() {
        return eventosPublicados().stream().map(Evento::tipo).toList();
    }

    protected Evento ultimoEvento(String tipo) {
        return eventosPublicados().stream().filter(e -> e.tipo().equals(tipo)).reduce((a, b) -> b).orElseThrow();
    }

    protected List<Evento> eventosPublicados() {
        await().atMost(Duration.ofSeconds(15)).until(() -> outbox.findTop50ByPublicadaEmIsNullOrderById().isEmpty());
        Message mensagem;
        while ((mensagem = rabbitTemplate.receive(FILA_EVENTOS)) != null) {
            JsonNode conteudo = jsonMapper.readTree(mensagem.getBody());
            RECEBIDOS.add(new Evento(mensagem.getMessageProperties().getReceivedRoutingKey(), conteudo,
                    mensagem.getMessageProperties().getHeaders()));
        }
        return RECEBIDOS.stream().filter(e -> e.conteudo().get("osId").asString().equals(osId)).toList();
    }
}
