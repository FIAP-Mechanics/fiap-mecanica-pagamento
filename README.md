# fiap-mecanica-pagamento

Microsserviço de orçamento e pagamento (Billing Service) da oficina mecânica: gera o orçamento da ordem de serviço, cobra pelo
Mercado Pago (Checkout Pro), confirma o pagamento e faz o estorno. Participa da saga orquestrada pelo serviço de Atendimento.

## Tecnologias

Java 21, Spring Boot 4, PostgreSQL 16, RabbitMQ 4, OpenTelemetry, JUnit 5, Testcontainers, ArchUnit, JaCoCo, Docker e
GitHub Actions.

## APIs

| Rota | Acesso |
|---|---|
| `GET /orcamentos/{osId}` | cliente dono da OS ou funcionário (`ADMIN`, `ATENDENTE`, `MECANICO`); para os demais, 404 |
| `POST /pagamentos/webhook` | público, com `x-signature` válida; sem segredo configurado, sempre 401 |

O Swagger fica em `http://localhost:8082/swagger-ui.html`.

## Mensagens

Consome a fila `pagamento.comandos` (exchange `mecanica.comandos`) e publica na exchange `mecanica.eventos`.

| Comando | Resultado |
|---|---|
| `pagamento.gerar-orcamento` | `pagamento.orcamento-enviado` ou `pagamento.orcamento-falhou` |
| `pagamento.cancelar-cobranca` | `pagamento.cobranca-cancelada` ou, se já estiver pago, `pagamento.pagamento-confirmado` |
| `pagamento.estornar-pagamento` | `pagamento.pagamento-estornado` ou `pagamento.estorno-falhou` |

O pagamento em si publica `pagamento.pagamento-confirmado` ou, na primeira recusa, `pagamento.pagamento-recusado`.

- Eventos saem por outbox, com confirmação do RabbitMQ; sem fila de destino, ficam guardados e são reenviados.
- Mensagem com `id` já processado é descartada. Comando novo sobre etapa concluída publica de novo o mesmo resultado.
- Falha temporária tem 5 tentativas antes da `pagamento.comandos.dlq`; mensagem inválida vai direto para lá.

## Pagamento

- O webhook só avisa: o serviço consulta o pagamento no Mercado Pago e confirma apenas se estiver aprovado, com valor, moeda e
  `external_reference` (o `osId`) iguais aos do orçamento.
- As cobranças pendentes também são consultadas periodicamente, então o fluxo funciona sem webhook.
- O cancelamento expira o link e consulta os pagamentos antes de responder. Cobranças canceladas continuam em acompanhamento até
  7 dias depois do prazo; um pagamento aprovado nesse período é estornado sem publicar evento.
- O estorno é total e usa sempre a mesma `X-Idempotency-Key` para o mesmo pagamento.

## Arquitetura

Clean Architecture/Hexagonal em `com.fiap.mecanica.pagamento`, com as regras de dependência verificadas por ArchUnit:

- `domain`: orçamento, itens e pagamento, sem framework;
- `application`: casos de uso e portas de entrada e saída;
- `adapter`: REST, RabbitMQ, agendamento, Mercado Pago, e-mail e persistência JPA;
- `infrastructure`: configuração do Spring.

```mermaid
flowchart LR
    OS[Atendimento] -- mecanica.comandos --> P[Pagamento]
    P -- outbox / mecanica.eventos --> OS
    P --> DB[(PostgreSQL)]
    P -- preferência, consulta e estorno --> MP[Mercado Pago]
    MP -- webhook assinado --> P
    P -- orçamento por e-mail --> C[Cliente]
```

## Execução local

```bash
MERCADOPAGO_ACCESS_TOKEN=... MERCADOPAGO_WEBHOOK_SECRET=... docker compose up -d --build
```

O compose sobe a aplicação (8082), o PostgreSQL (5434) e o RabbitMQ (painel em `http://localhost:15674`, usuário e senha
`mecanica`). Sem o Atendimento no ar não existe a fila `atendimento.eventos`, e os eventos aguardam na outbox.

| Variável | Descrição | Padrão |
|---|---|---|
| `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD` | Conexão com o PostgreSQL | `localhost:5434/mecanica_pagamento` |
| `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD` | Conexão com o RabbitMQ | `localhost`, `5672`, `mecanica`, `mecanica` |
| `JWT_SECRET` | Segredo HS256, com no mínimo 32 bytes, igual em todos os serviços | valor de desenvolvimento |
| `MERCADOPAGO_BASE_URL` | Endereço da API | `https://api.mercadopago.com` |
| `MERCADOPAGO_ACCESS_TOKEN` | Credencial da aplicação no Mercado Pago | vazio; a cobrança falha |
| `MERCADOPAGO_WEBHOOK_SECRET` | Assinatura secreta do webhook | vazio; todo webhook é rejeitado |
| `MERCADOPAGO_NOTIFICATION_URL` | URL HTTPS pública do webhook | vazio; não é enviada |
| `PAGAMENTO_CONSULTA_INTERVALO` | Intervalo da consulta periódica | `30s` |
| `PAGAMENTO_OUTBOX_INTERVALO` | Intervalo do publicador da outbox | `1s` |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS_ENABLE` | Servidor SMTP | Gmail |
| `NOTIFICACAO_EMAIL_REMETENTE` | Remetente; `skip` desliga o envio | `skip` |
| `OBSERVABILITY_EXPORT_ENABLED`, `OTLP_ENDPOINT`, `NEW_RELIC_LICENSE_KEY` | Envio de métricas e traces | desligado |

O gateway não pode trocar o cabeçalho `x-request-id` enviado pelo Mercado Pago, porque ele faz parte do texto assinado.

## Kubernetes e deploy

Os manifests ficam em [`k8s/`](k8s), com overlays `local`, `homologacao` e `producao`. A plataforma compartilhada (Kong, RabbitMQ,
bancos e secrets) está em [`fiap-mecanica-k8s-infra`](https://github.com/FIAP-Mechanics/fiap-mecanica-k8s-infra), que também
sobe a stack completa em um cluster local com `scripts/kind-local.sh`.

- `ci.yml`: em todo PR, build, testes, cobertura mínima, análise no SonarQube Cloud (se `SONAR_TOKEN` existir) e build da imagem.
- `deploy.yml`: push em `homologacao` ou `main` testa, publica a imagem no GHCR e faz o deploy no EKS do ambiente correspondente.

## Simulador do Mercado Pago

[`simulador/`](simulador) imita as rotas usadas do Mercado Pago, para testes e demonstração sem conta. Depois de gerar o orçamento,
`POST /simulador/pagar/{osId}?status=approved` faz o papel do cliente no Checkout Pro; use `status=rejected` para recusar e
`webhook=false` para não enviar o aviso. É usado só no overlay `local` e nos testes BDD.

## Testes

```bash
./mvnw verify
```

Precisa do Docker: PostgreSQL e RabbitMQ sobem com Testcontainers, e o Mercado Pago é simulado. O build falha com menos de 80% de
cobertura de linhas ou de branches. Cobertura medida: 98,1% de linhas e 91,2% de branches. O relatório fica em
`target/site/jacoco/index.html`.
