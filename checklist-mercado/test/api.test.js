import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import { criarApp } from '../server.js';

// Com TESTE_PG=postgres://... os mesmos testes rodam no Postgres, como na nuvem (apaga o esquema "checklist" desse banco).
async function bancoPg(t) {
  const { default: postgres } = await import('postgres');
  const { bancoPostgres, OPCOES } = await import('../nuvem/banco-postgres.js');
  const sql = postgres(process.env.TESTE_PG, { ...OPCOES, onnotice() {} });
  t.after(() => sql.end());
  await sql.unsafe('DROP SCHEMA IF EXISTS checklist CASCADE; CREATE SCHEMA checklist; SET search_path=checklist;' + fs.readFileSync(new URL('../esquema.sql', import.meta.url), 'utf8'));
  return bancoPostgres(sql);
}

async function montar(t, inicio = '2026-03-10T10:00:00Z') { // 07:00 em São Paulo, terça-feira
  const rel = { agora: new Date(inicio) };
  const app = criarApp({ agora: () => rel.agora, codigo: '123456', ...(process.env.TESTE_PG ? { db: await bancoPg(t) } : {}) });
  await new Promise(r => app.servidor.listen(0, r));
  t.after(() => { app.servidor.closeAllConnections(); app.servidor.close(); });
  const base = `http://localhost:${app.servidor.address().port}/api/`;
  const cliente = () => { let cookie = ''; return async (metodo, rota, corpo) => {
    const r = await fetch(base + rota, { method: metodo, headers: { cookie, ...(corpo ? { 'Content-Type': 'application/json' } : {}) }, body: corpo && JSON.stringify(corpo) });
    const c = r.headers.get('set-cookie'); if (c) cookie = c.split(';')[0];
    return { status: r.status, ...{ j: await r.json() } };
  }; };
  const gerente = cliente();
  assert.equal((await gerente('POST', 'instalar', { codigo: '123456', loja: 'Bom Preço', nome: 'Rita', pin: '654321' })).status, 200);
  const novo = async (nome, pin = '1234') => { assert.equal((await gerente('POST', 'equipe', { nome, pin })).status, 200); const c = cliente(); assert.equal((await c('POST', 'entrar', { nome, pin })).status, 200); return c; };
  return { rel, gerente, cliente, novo };
}
const dia = async (c, q = '') => (await c('GET', 'estado' + q)).j;

test('marcar registra nome e hora, e a primeira marca vale', async t => {
  const { novo } = await montar(t);
  const ana = await novo('Ana'), beto = await novo('Beto');
  const e = await dia(ana, '?turno=abertura'), id = e.tarefas[0].id;
  await ana('POST', 'marcar', { id, data: e.hoje, feito: true });
  await beto('POST', 'marcar', { id, data: e.hoje, feito: true });
  const f = (await dia(beto, '?turno=abertura')).tarefas[0];
  assert.equal(f.quem, 'Ana'); assert.equal(f.hora, '07:00');
  assert.equal((await beto('POST', 'marcar', { id, data: e.hoje, feito: false })).status, 403);
  assert.equal((await ana('POST', 'marcar', { id, data: e.hoje, feito: false })).status, 200);
});

test('fechamento depois da meia-noite conta no dia certo', async t => {
  const { rel, gerente } = await montar(t);
  rel.agora = new Date('2026-03-11T03:30:00Z'); // 00:30
  const e = await dia(gerente);
  assert.equal(e.hoje, '2026-03-10'); assert.equal(e.turno, 'fechamento'); assert.equal(e.faltam_min, -150);
});

test('abertura avisa o que ficou do fechamento anterior e pula dia fechado', async t => {
  const { rel, gerente } = await montar(t);
  await gerente('PUT', 'config', { loja: 'Bom Preço', limite_abertura: '08:00', limite_fechamento: '22:00', dias: [1, 2, 4, 5, 6] });
  let e = await dia(gerente, '?turno=fechamento');
  assert.equal(e.anterior.turno, 'abertura');
  for (const x of e.tarefas.slice(1)) await gerente('POST', 'marcar', { id: x.id, data: e.hoje, feito: true });
  rel.agora = new Date('2026-03-12T10:00:00Z'); // quinta; quarta não abre
  const a = await dia(gerente, '?turno=abertura');
  assert.equal(a.anterior.data, '2026-03-10'); assert.deepEqual(a.anterior.tarefas, [e.tarefas[0].texto]);
  assert.equal((await gerente('POST', 'marcar', { id: e.tarefas[0].id, data: '2026-03-10', feito: true })).status, 409);
});

test('remover tarefa mantém o histórico', async t => {
  const { rel, gerente } = await montar(t);
  const e = await dia(gerente, '?turno=abertura');
  rel.agora = new Date('2026-03-11T10:00:00Z');
  await gerente('DELETE', `tarefas/${e.tarefas[0].id}`, {});
  assert.equal((await dia(gerente, '?turno=abertura')).tarefas.length, e.tarefas.length - 1);
  assert.equal((await dia(gerente, '?turno=abertura&data=2026-03-10')).tarefas.length, e.tarefas.length);
});

test('acessos protegidos', async t => {
  const { gerente, cliente, novo } = await montar(t);
  const x = cliente();
  assert.equal((await x('GET', 'estado')).status, 401);
  assert.equal((await x('POST', 'instalar', { codigo: '123456', loja: 'a', nome: 'b', pin: '999999' })).status, 409);
  const ana = await novo('Ana');
  assert.equal((await ana('GET', 'equipe')).status, 403);
  assert.equal((await ana('POST', 'tarefas', {})).status, 403);
  for (let i = 0; i < 5; i++) assert.equal((await x('POST', 'entrar', { nome: 'ana', pin: '0000' })).status, 401);
  assert.equal((await x('POST', 'entrar', { nome: 'Ana', pin: '1234' })).status, 429);
  const id = (await gerente('GET', 'equipe')).j.find(p => p.nome === 'Ana').id;
  await gerente('PUT', `equipe/${id}`, { pin: '4321' });
  assert.equal((await ana('GET', 'estado')).status, 401); // sessão antiga cai
  assert.equal((await x('POST', 'entrar', { nome: 'Ana', pin: '4321' })).status, 200);
  await gerente('DELETE', `equipe/${id}`, {});
  assert.equal((await x('GET', 'estado')).status, 401);
});

test('tentativas simultâneas não furam o bloqueio, que acaba sozinho', async t => {
  const { rel, cliente, novo } = await montar(t);
  await novo('Ana');
  const x = cliente();
  const r = await Promise.all(Array.from({ length: 20 }, () => x('POST', 'entrar', { nome: 'Ana', pin: '0000' })));
  assert.equal(r.filter(i => i.status === 401).length, 5);
  assert.equal(r.filter(i => i.status === 429).length, 15);
  rel.agora = new Date(rel.agora.getTime() + 16 * 60000);
  assert.equal((await x('POST', 'entrar', { nome: 'Ana', pin: '1234' })).status, 200);
});

test('histórico só para gerente e código de instalação nunca vaza', async t => {
  const { gerente, novo } = await montar(t);
  const ana = await novo('Ana'), e = await dia(ana, '?turno=abertura');
  await ana('POST', 'marcar', { id: e.tarefas[0].id, data: e.hoje, feito: true });
  assert.equal((await ana('GET', 'historico')).status, 403);
  const [l] = (await gerente('GET', 'historico')).j;
  assert.deepEqual([l.data, l.hora, l.nome], ['2026-03-10', '07:00', 'Ana']);
  assert.deepEqual(Object.keys(e.config).sort(), ['dias', 'limite_abertura', 'limite_fechamento', 'loja']);
});

test('nome repetido é recusado', async t => {
  const { gerente, novo } = await montar(t);
  await novo('José');
  assert.equal((await gerente('POST', 'equipe', { nome: 'jose', pin: '1234' })).status, 409);
});
