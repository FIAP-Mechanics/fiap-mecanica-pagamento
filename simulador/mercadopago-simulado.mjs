// Imita as rotas do Mercado Pago usadas pelo serviço, para demonstração e testes sem conta nem internet.
// POST /simulador/pagar/{external_reference} faz o papel do cliente na página do Checkout Pro.
import { createHmac, randomUUID } from 'node:crypto';
import { createServer } from 'node:http';

const porta = Number(process.env.PORT ?? 8090);
const segredo = process.env.MERCADOPAGO_WEBHOOK_SECRET ?? 'local';
const webhook = process.env.WEBHOOK_URL ?? '';
const urlPublica = process.env.URL_PUBLICA ?? `http://localhost:${porta}`;
const preferencias = new Map();
const pagamentos = new Map();
const estornos = new Map();
let falharProximaPreferencia = 0;
let proximoId = 1000;

const corpo = async (req) => {
  let texto = '';
  for await (const parte of req) texto += parte;
  return texto ? JSON.parse(texto) : {};
};

const notificar = async (id) => {
  if (!webhook) return;
  const ts = String(Date.now());
  const requestId = randomUUID();
  const v1 = createHmac('sha256', segredo).update(`id:${id};request-id:${requestId};ts:${ts};`).digest('hex');
  await fetch(`${webhook}?data.id=${id}&type=payment`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'x-request-id': requestId, 'x-signature': `ts=${ts},v1=${v1}` },
    body: JSON.stringify({ type: 'payment', action: 'payment.updated', data: { id: String(id) } }),
  }).then((r) => console.log(`webhook ${id}: ${r.status}`), (e) => console.log(`webhook ${id}: ${e.message}`));
};

const tratar = async (req) => {
  const url = new URL(req.url, urlPublica);
  const rota = `${req.method} ${url.pathname}`;
  let m;

  if (rota === 'GET /saude') return [200, { ok: true }];

  if (rota === 'POST /checkout/preferences') {
    if (falharProximaPreferencia > 0) {
      falharProximaPreferencia -= 1;
      return [400, { message: 'invalid items', status: 400 }];
    }
    const id = randomUUID();
    const preferencia = { ...(await corpo(req)), id, init_point: `${urlPublica}/checkout/${id}` };
    preferencias.set(id, preferencia);
    return [201, preferencia];
  }
  if ((m = rota.match(/^PUT \/checkout\/preferences\/([^/]+)$/))) {
    if (!preferencias.has(m[1])) return [404, { message: 'not found', status: 404 }];
    preferencias.set(m[1], { ...preferencias.get(m[1]), ...(await corpo(req)) });
    return [200, preferencias.get(m[1])];
  }
  if (rota === 'GET /v1/payments/search') {
    const referencia = url.searchParams.get('external_reference');
    const results = [...pagamentos.values()].filter((p) => p.external_reference === referencia);
    return [200, { paging: { total: results.length, limit: 30, offset: 0 }, results }];
  }
  if ((m = rota.match(/^GET \/v1\/payments\/(\d+)$/))) {
    const pagamento = pagamentos.get(Number(m[1]));
    return pagamento ? [200, pagamento] : [404, { message: 'Payment not found', status: 404 }];
  }
  if ((m = rota.match(/^GET \/v1\/payments\/(\d+)\/refunds$/))) {
    return [200, [...estornos.values()].filter((e) => e.payment_id === Number(m[1]))];
  }
  if ((m = rota.match(/^POST \/v1\/payments\/(\d+)\/refunds$/))) {
    const chave = req.headers['x-idempotency-key'];
    if (!chave) return [400, { message: 'X-Idempotency-Key ausente', status: 400 }];
    if (estornos.has(chave)) return [201, estornos.get(chave)];
    const pagamento = pagamentos.get(Number(m[1]));
    if (!pagamento) return [404, { message: 'Payment not found', status: 404 }];
    if (pagamento.status !== 'approved') return [400, { message: 'pagamento não aprovado', status: 400 }];
    Object.assign(pagamento, { status: 'refunded', transaction_amount_refunded: pagamento.transaction_amount });
    const estorno = { id: proximoId++, payment_id: pagamento.id, amount: pagamento.transaction_amount, status: 'approved' };
    estornos.set(chave, estorno);
    return [201, estorno];
  }

  if (rota === 'POST /simulador/falhar-preferencia') {
    falharProximaPreferencia += 1;
    return [200, { falharProximaPreferencia }];
  }
  if ((m = rota.match(/^POST \/simulador\/pagar\/([^/]+)$/))) {
    const status = url.searchParams.get('status') ?? 'approved';
    const preferencia = [...preferencias.values()].findLast((p) => p.external_reference === m[1]);
    if (!preferencia) return [404, { message: 'preferência não encontrada' }];
    const total = preferencia.items.reduce((soma, i) => soma + i.quantity * i.unit_price, 0);
    const pagamento = {
      id: proximoId++, status, status_detail: status === 'approved' ? 'accredited' : 'cc_rejected_other_reason',
      external_reference: m[1], transaction_amount: Math.round(total * 100) / 100, transaction_amount_refunded: 0,
      currency_id: 'BRL', date_created: new Date().toISOString(),
      date_approved: status === 'approved' ? new Date().toISOString() : null,
    };
    pagamentos.set(pagamento.id, pagamento);
    if (url.searchParams.get('webhook') !== 'false') await notificar(pagamento.id);
    return [201, pagamento];
  }
  return [404, { message: `rota não simulada: ${rota}`, status: 404 }];
};

createServer(async (req, res) => {
  const [status, resposta] = await tratar(req).catch((e) => [500, { message: e.message }]);
  console.log(`${req.method} ${req.url} ${status}`);
  res.writeHead(status, { 'Content-Type': 'application/json' }).end(JSON.stringify(resposta));
}).listen(porta, () => console.log(`Mercado Pago simulado na porta ${porta}`));
