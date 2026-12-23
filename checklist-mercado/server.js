import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { DatabaseSync } from 'node:sqlite';
import { randomBytes, randomInt, scryptSync, timingSafeEqual, createHash } from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { SETORES, TAREFAS_PADRAO } from './tarefas-padrao.js';

const AQUI = path.dirname(fileURLToPath(import.meta.url));
const VIRADA = 4 * 60; // o "dia da loja" vira às 04:00, para o fechamento poder passar da meia-noite
const TURNOS = ['abertura', 'fechamento'];
const SESSAO_DIAS = 30;
const ARQUIVOS = { '/': ['index.html', 'text/html'], '/app.js': ['app.js', 'text/javascript'], '/style.css': ['style.css', 'text/css'] };

class Erro extends Error { constructor(status, msg) { super(msg); this.status = status; } }

const hashPin = (pin, sal) => scryptSync(pin, sal, 32);
const hashToken = t => createHash('sha256').update(t).digest('hex');
const somaDias = (data, n) => new Date(Date.parse(data + 'T12:00:00Z') + n * 864e5).toISOString().slice(0, 10);
const diaSemana = data => new Date(data + 'T12:00:00Z').getUTCDay();
const minutos = hhmm => { const [h, m] = hhmm.split(':').map(Number); return (h * 60 + m - VIRADA + 1440) % 1440; };

function texto(v, nome, max, obrigatorio = true) {
  const t = typeof v === 'string' ? v.trim().replace(/\s+/g, ' ') : '';
  if (obrigatorio && !t) throw new Erro(400, `Preencha: ${nome}.`);
  if (t.length > max) throw new Erro(400, `${nome}: use no máximo ${max} letras.`);
  return t;
}
function validarPin(pin, gerente) {
  const min = gerente ? 6 : 4;
  if (typeof pin !== 'string' || !/^\d+$/.test(pin) || pin.length < min || pin.length > 10)
    throw new Erro(400, `A senha precisa ter de ${min} a 10 números.`);
  return pin;
}

export function criarApp({ arquivo = ':memory:', fuso = 'America/Sao_Paulo', agora = () => new Date(), codigo } = {}) {
  const db = new DatabaseSync(arquivo);
  db.exec(`
    PRAGMA journal_mode=WAL; PRAGMA foreign_keys=ON;
    CREATE TABLE IF NOT EXISTS config(chave TEXT PRIMARY KEY, valor TEXT NOT NULL);
    CREATE TABLE IF NOT EXISTS pessoas(id INTEGER PRIMARY KEY, nome TEXT NOT NULL, chave TEXT NOT NULL, gerente INTEGER NOT NULL DEFAULT 0,
      sal BLOB NOT NULL, pin BLOB NOT NULL, ativo INTEGER NOT NULL DEFAULT 1, erros INTEGER NOT NULL DEFAULT 0, bloqueado_ate INTEGER NOT NULL DEFAULT 0);
    CREATE UNIQUE INDEX IF NOT EXISTS pessoa_ativa ON pessoas(chave) WHERE ativo=1;
    CREATE TABLE IF NOT EXISTS sessoes(token TEXT PRIMARY KEY, pessoa_id INTEGER NOT NULL REFERENCES pessoas(id), expira INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS tarefas(id INTEGER PRIMARY KEY, turno TEXT NOT NULL, setor TEXT NOT NULL, texto TEXT NOT NULL, dica TEXT NOT NULL DEFAULT '',
      desde TEXT NOT NULL, ate TEXT);
    CREATE TABLE IF NOT EXISTS marcas(data TEXT NOT NULL, tarefa_id INTEGER NOT NULL REFERENCES tarefas(id), pessoa_id INTEGER NOT NULL REFERENCES pessoas(id),
      quando INTEGER NOT NULL, PRIMARY KEY(data, tarefa_id));
  `);
  const um = (sql, ...p) => db.prepare(sql).get(...p);
  const todos = (sql, ...p) => db.prepare(sql).all(...p);
  const roda = (sql, ...p) => db.prepare(sql).run(...p);
  const chaveNome = n => n.toLocaleLowerCase('pt-BR').normalize('NFD').replace(/\p{M}/gu, '');

  const instalado = () => !!um('SELECT 1 FROM pessoas LIMIT 1');
  codigo ??= String(randomInt(100000, 1000000));

  const fmtData = new Intl.DateTimeFormat('en-CA', { timeZone: fuso, year: 'numeric', month: '2-digit', day: '2-digit' });
  const fmtHora = new Intl.DateTimeFormat('pt-BR', { timeZone: fuso, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });
  const hoje = () => fmtData.format(new Date(agora().getTime() - VIRADA * 60000));
  const hora = ms => fmtHora.format(new Date(ms));

  const config = () => ({ loja: 'Meu Mercado', limite_abertura: '08:00', limite_fechamento: '22:00', dias: [0, 1, 2, 3, 4, 5, 6],
    ...Object.fromEntries(todos('SELECT * FROM config').map(c => [c.chave, JSON.parse(c.valor)])) });

  const listar = (data, turno) => todos(`
    SELECT t.id, t.setor, t.texto, t.dica, m.quando, m.pessoa_id, p.nome AS quem FROM tarefas t
    LEFT JOIN marcas m ON m.tarefa_id=t.id AND m.data=? LEFT JOIN pessoas p ON p.id=m.pessoa_id
    WHERE t.turno=? AND t.desde<=? AND (t.ate IS NULL OR t.ate>?) ORDER BY t.id`, data, turno, data, data)
    .map(t => ({ ...t, hora: t.quando ? hora(t.quando) : null }));

  // Turno anterior que a loja teve de fato, para lembrar o que ficou para trás.
  function anterior(data, turno, dias) {
    if (turno === 'fechamento') return { data, turno: 'abertura' };
    for (let i = 1; i <= 7; i++) { const d = somaDias(data, -i); if (dias.includes(diaSemana(d))) return { data: d, turno: 'fechamento' }; }
    return null;
  }

  function estado(pessoa, q) {
    const c = config(), dia = hoje(), min = minutos(hora(agora().getTime()));
    const data = q.get('data') || dia;
    if (!/^\d{4}-\d{2}-\d{2}$/.test(data) || Number.isNaN(Date.parse(data)) || data > dia) throw new Erro(400, 'Data inválida.');
    // Sem turno escolhido: abre no fechamento a partir de 4 horas antes do horário limite dele.
    const turno = TURNOS.includes(q.get('turno')) ? q.get('turno') : (min >= minutos(c.limite_fechamento) - 240 ? 'fechamento' : 'abertura');
    const limite = c['limite_' + turno];
    const ant = data === dia ? anterior(data, turno, c.dias) : null;
    const esquecidas = ant ? listar(ant.data, ant.turno).filter(t => !t.quando).map(t => t.texto) : [];
    return { loja: c.loja, config: c, setores: SETORES, eu: { id: pessoa.id, nome: pessoa.nome, gerente: !!pessoa.gerente }, hoje: dia, data, turno, limite,
      faltam_min: data === dia ? minutos(limite) - min : null, aberta: c.dias.includes(diaSemana(data)),
      tarefas: listar(data, turno), anterior: esquecidas.length ? { ...ant, tarefas: esquecidas } : null };
  }

  function criarPessoa(nome, pin, gerente) {
    nome = texto(nome, 'nome', 40); validarPin(pin, gerente);
    if (um('SELECT 1 FROM pessoas WHERE chave=? AND ativo=1', chaveNome(nome))) throw new Erro(409, 'Já existe alguém com esse nome. Use também o sobrenome.');
    const sal = randomBytes(16);
    return Number(roda('INSERT INTO pessoas(nome,chave,gerente,sal,pin) VALUES(?,?,?,?,?)', nome, chaveNome(nome), gerente ? 1 : 0, sal, hashPin(pin, sal)).lastInsertRowid);
  }
  function abrirSessao(id, req, res) {
    const token = randomBytes(32).toString('base64url');
    roda('DELETE FROM sessoes WHERE expira<?', agora().getTime());
    roda('INSERT INTO sessoes VALUES(?,?,?)', hashToken(token), id, agora().getTime() + SESSAO_DIAS * 864e5);
    const seguro = req.headers['x-forwarded-proto'] === 'https' ? '; Secure' : '';
    res.setHeader('Set-Cookie', `sessao=${token}; HttpOnly; SameSite=Strict; Path=/; Max-Age=${SESSAO_DIAS * 86400}${seguro}`);
  }
  const tokenDe = req => /(?:^|;\s*)sessao=([\w-]+)/.exec(req.headers.cookie || '')?.[1];
  const quemE = req => { const t = tokenDe(req); return t && um('SELECT p.* FROM sessoes s JOIN pessoas p ON p.id=s.pessoa_id WHERE s.token=? AND s.expira>? AND p.ativo=1', hashToken(t), agora().getTime()); };

  function entrar(b, req, res) {
    const nome = texto(b.nome, 'nome', 40), p = um('SELECT * FROM pessoas WHERE chave=? AND ativo=1', chaveNome(nome));
    const falha = () => new Erro(401, 'Nome ou senha incorretos.');
    if (typeof b.pin !== 'string' || b.pin.length > 10) throw falha();
    if (!p) { hashPin(b.pin, 'x'); throw falha(); }
    if (p.bloqueado_ate > agora().getTime()) throw new Erro(429, 'Muitas tentativas erradas. Tente de novo em 15 minutos ou peça uma senha nova ao gerente.');
    if (!timingSafeEqual(hashPin(b.pin, p.sal), Buffer.from(p.pin))) {
      const erros = p.erros + 1;
      roda('UPDATE pessoas SET erros=?, bloqueado_ate=? WHERE id=?', erros % 5, erros >= 5 ? agora().getTime() + 15 * 60000 : 0, p.id);
      throw falha();
    }
    roda('UPDATE pessoas SET erros=0, bloqueado_ate=0 WHERE id=?', p.id);
    abrirSessao(p.id, req, res);
    return { ok: true };
  }

  function instalar(b, req, res) {
    if (instalado()) throw new Erro(409, 'O sistema já foi configurado.');
    if (String(b.codigo ?? '').trim() !== codigo) throw new Erro(403, 'Código de instalação incorreto. Ele aparece na janela onde o sistema foi iniciado.');
    const loja = texto(b.loja, 'nome do mercado', 60);
    db.exec('BEGIN');
    try {
      const id = criarPessoa(b.nome, b.pin, true);
      roda('INSERT OR REPLACE INTO config VALUES(?,?)', 'loja', JSON.stringify(loja));
      for (const [turno, setor, t, dica] of TAREFAS_PADRAO) roda('INSERT INTO tarefas(turno,setor,texto,dica,desde) VALUES(?,?,?,?,?)', turno, setor, t, dica, hoje());
      db.exec('COMMIT');
      abrirSessao(id, req, res);
    } catch (e) { db.exec('ROLLBACK'); throw e; }
    return { ok: true };
  }

  function marcar(eu, b) {
    const dia = hoje();
    // A tela pode ter ficado aberta desde ontem: não deixa marcar no dia errado.
    if (b.data !== dia) throw new Erro(409, 'O dia virou. A lista foi atualizada.');
    const t = um('SELECT id FROM tarefas WHERE id=? AND desde<=? AND ate IS NULL', Number(b.id), dia);
    if (!t) throw new Erro(404, 'Essa tarefa foi removida da lista.');
    if (b.feito) roda('INSERT OR IGNORE INTO marcas VALUES(?,?,?,?)', dia, t.id, eu.id, agora().getTime());
    else {
      const m = um('SELECT pessoa_id FROM marcas WHERE data=? AND tarefa_id=?', dia, t.id);
      if (m && m.pessoa_id !== eu.id && !eu.gerente) throw new Erro(403, 'Só quem marcou ou o gerente pode desmarcar.');
      roda('DELETE FROM marcas WHERE data=? AND tarefa_id=?', dia, t.id);
    }
    return { ok: true };
  }

  function dadosTarefa(b) {
    if (!TURNOS.includes(b.turno)) throw new Erro(400, 'Escolha abertura ou fechamento.');
    if (!SETORES.includes(b.setor)) throw new Erro(400, 'Escolha um setor.');
    return [b.turno, b.setor, texto(b.texto, 'tarefa', 140), texto(b.dica, 'dica', 200, false)];
  }

  function salvarConfig(b) {
    const hm = v => { if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(v)) throw new Erro(400, 'Horário inválido.'); return v; };
    if (!Array.isArray(b.dias) || !b.dias.length || !b.dias.every(d => Number.isInteger(d) && d >= 0 && d <= 6)) throw new Erro(400, 'Marque pelo menos um dia de funcionamento.');
    const novo = { loja: texto(b.loja, 'nome do mercado', 60), limite_abertura: hm(b.limite_abertura), limite_fechamento: hm(b.limite_fechamento), dias: b.dias };
    for (const [k, v] of Object.entries(novo)) roda('INSERT OR REPLACE INTO config VALUES(?,?)', k, JSON.stringify(v));
    return { ok: true };
  }

  function rota(req, res, url, b) {
    const r = `${req.method} ${url.pathname.replace(/\/\d+(?=\/|$)/, '/:id')}`, id = Number(/\/(\d+)/.exec(url.pathname)?.[1]);
    if (r === 'GET /api/inicio') return { instalado: instalado(), logado: !!quemE(req), loja: config().loja };
    if (r === 'POST /api/instalar') return instalar(b, req, res);
    if (r === 'POST /api/entrar') return entrar(b, req, res);

    const eu = quemE(req);
    if (!eu) throw new Erro(401, 'Entre com seu nome e senha.');
    if (r === 'GET /api/estado') return estado(eu, url.searchParams);
    if (r === 'POST /api/marcar') return marcar(eu, b);
    if (r === 'POST /api/sair') {
      roda('DELETE FROM sessoes WHERE token=?', hashToken(tokenDe(req)));
      res.setHeader('Set-Cookie', 'sessao=; HttpOnly; SameSite=Strict; Path=/; Max-Age=0');
      return { ok: true };
    }

    if (!eu.gerente) throw new Erro(403, 'Só o gerente pode fazer isso.');
    const existe = tabela => { if (!um(`SELECT 1 FROM ${tabela} WHERE id=?`, id)) throw new Erro(404, 'Não encontrado.'); };
    switch (r) {
      case 'PUT /api/config': return salvarConfig(b);
      case 'POST /api/tarefas': roda('INSERT INTO tarefas(turno,setor,texto,dica,desde) VALUES(?,?,?,?,?)', ...dadosTarefa(b), hoje()); return { ok: true };
      case 'PUT /api/tarefas/:id': existe('tarefas'); roda('UPDATE tarefas SET turno=?,setor=?,texto=?,dica=? WHERE id=?', ...dadosTarefa(b), id); return { ok: true };
      case 'DELETE /api/tarefas/:id': existe('tarefas'); roda('UPDATE tarefas SET ate=? WHERE id=? AND ate IS NULL', hoje(), id); return { ok: true };
      case 'GET /api/equipe': return todos('SELECT id,nome,gerente FROM pessoas WHERE ativo=1 ORDER BY nome COLLATE NOCASE');
      case 'POST /api/equipe': criarPessoa(b.nome, b.pin, !!b.gerente); return { ok: true };
      case 'PUT /api/equipe/:id': {
        existe('pessoas');
        const p = um('SELECT gerente FROM pessoas WHERE id=?', id), sal = randomBytes(16);
        validarPin(b.pin, p.gerente);
        roda('UPDATE pessoas SET sal=?,pin=?,erros=0,bloqueado_ate=0 WHERE id=?', sal, hashPin(b.pin, sal), id);
        roda('DELETE FROM sessoes WHERE pessoa_id=? AND token<>?', id, hashToken(tokenDe(req)));
        return { ok: true };
      }
      case 'DELETE /api/equipe/:id':
        existe('pessoas');
        if (id === eu.id) throw new Erro(400, 'Você não pode remover a si mesmo.');
        roda('UPDATE pessoas SET ativo=0 WHERE id=?', id); roda('DELETE FROM sessoes WHERE pessoa_id=?', id);
        return { ok: true };
    }
    throw new Erro(404, 'Não encontrado.');
  }

  async function corpo(req) {
    if (!/^application\/json/.test(req.headers['content-type'] || '')) throw new Erro(415, 'Formato inválido.');
    let s = '';
    for await (const p of req) { s += p; if (s.length > 10000) throw new Erro(413, 'Dados grandes demais.'); }
    try { const j = JSON.parse(s || '{}'); if (j && typeof j === 'object') return j; } catch { /* cai no erro abaixo */ }
    throw new Erro(400, 'Dados inválidos.');
  }

  const servidor = http.createServer(async (req, res) => {
    res.setHeader('X-Content-Type-Options', 'nosniff');
    res.setHeader('Content-Security-Policy', "default-src 'self'; img-src 'self' data:; frame-ancestors 'none'");
    res.setHeader('Cache-Control', 'no-cache');
    try {
      const url = new URL(req.url, 'http://x');
      if (!url.pathname.startsWith('/api/')) {
        const a = ARQUIVOS[url.pathname];
        if (!a) { res.writeHead(404).end(); return; }
        res.setHeader('Content-Type', a[1] + '; charset=utf-8');
        res.end(fs.readFileSync(path.join(AQUI, 'public', a[0])));
        return;
      }
      const saida = rota(req, res, url, req.method === 'GET' ? {} : await corpo(req));
      res.setHeader('Content-Type', 'application/json; charset=utf-8');
      res.end(JSON.stringify(saida));
    } catch (e) {
      if (!e.status) console.error(e);
      res.writeHead(e.status || 500, { 'Content-Type': 'application/json; charset=utf-8' });
      res.end(JSON.stringify({ erro: e.status ? e.message : 'Algo deu errado no servidor. Tente de novo.' }));
    }
  });
  return { servidor, db, codigo, instalado };
}

if (process.argv[1] && fs.realpathSync(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const porta = Number(process.env.PORT) || 3000;
  const pasta = process.env.PASTA_DADOS || path.join(AQUI, 'dados');
  fs.mkdirSync(pasta, { recursive: true });
  const app = criarApp({ arquivo: path.join(pasta, 'checklist.db'), fuso: process.env.FUSO || undefined });
  app.servidor.listen(porta, () => {
    console.log(`\nChecklist do mercado no ar.\n  Neste computador: http://localhost:${porta}`);
    for (const r of Object.values(os.networkInterfaces()).flat()) if (r.family === 'IPv4' && !r.internal) console.log(`  No celular (mesmo Wi-Fi): http://${r.address}:${porta}`);
    if (!app.instalado()) console.log(`\n  CÓDIGO DE INSTALAÇÃO: ${app.codigo}\n  Digite-o na primeira tela para criar o gerente.\n`);
  });
}
