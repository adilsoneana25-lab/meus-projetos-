// Regras do checklist. Não sabe nada de rede nem de qual banco está por trás:
// server.js usa com SQLite (computador da loja) e nuvem/funcao.ts com Postgres (Supabase).
import { Buffer } from 'node:buffer';
import { randomBytes, scryptSync, timingSafeEqual, createHash } from 'node:crypto';
import { SETORES, TAREFAS_PADRAO } from './tarefas-padrao.js';

const VIRADA = 4 * 60; // o "dia da loja" vira às 04:00, para o fechamento poder passar da meia-noite
const TURNOS = ['abertura', 'fechamento'];
const SESSAO_DIAS = 30;
export const LIMITE_CORPO = 10000;
class Erro extends Error { constructor(status, msg) { super(msg); this.status = status; } }

const hashPin = (pin, sal) => scryptSync(pin, sal, 32).toString('hex');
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

// db: { todos(sql, params) => linhas, transacao(async tx => ...) }. codigo: função que devolve o código de instalação.
export function criarNucleo({ db, codigo, fuso = 'America/Sao_Paulo', agora = () => new Date() }) {
  const todos = (sql, ...p) => db.todos(sql, p);
  const um = async (sql, ...p) => (await db.todos(sql, p))[0];
  const chaveNome = n => n.toLocaleLowerCase('pt-BR').normalize('NFD').replace(/\p{M}/gu, '');

  const instalado = async () => !!(await um('SELECT 1 AS x FROM pessoas LIMIT 1'));

  const fmtData = new Intl.DateTimeFormat('en-CA', { timeZone: fuso, year: 'numeric', month: '2-digit', day: '2-digit' });
  const fmtHora = new Intl.DateTimeFormat('pt-BR', { timeZone: fuso, hour: '2-digit', minute: '2-digit', hourCycle: 'h23' });
  const hoje = () => fmtData.format(new Date(agora().getTime() - VIRADA * 60000));
  const hora = ms => fmtHora.format(new Date(ms));

  async function config() {
    const c = { loja: 'Meu Mercado', limite_abertura: '08:00', limite_fechamento: '22:00', dias: [0, 1, 2, 3, 4, 5, 6] };
    for (const l of await todos('SELECT chave, valor FROM config')) if (l.chave in c) c[l.chave] = JSON.parse(l.valor); // só o que a tela pode ver
    return c;
  }
  const gravarConfig = (b, k, v) => b.todos('INSERT INTO config(chave,valor) VALUES(?,?) ON CONFLICT(chave) DO UPDATE SET valor=excluded.valor', [k, JSON.stringify(v)]);

  const listar = async (data, turno) => (await todos(`
    SELECT t.id, t.setor, t.texto, t.dica, m.quando, m.pessoa_id, p.nome AS quem FROM tarefas t
    LEFT JOIN marcas m ON m.tarefa_id=t.id AND m.data=? LEFT JOIN pessoas p ON p.id=m.pessoa_id
    WHERE t.turno=? AND t.desde<=? AND (t.ate IS NULL OR t.ate>?) ORDER BY t.id`, data, turno, data, data))
    .map(t => ({ ...t, quando: t.quando ? Number(t.quando) : null, hora: t.quando ? hora(Number(t.quando)) : null }));

  // Turno anterior que a loja teve de fato, para lembrar o que ficou para trás.
  function anterior(data, turno, dias) {
    if (turno === 'fechamento') return { data, turno: 'abertura' };
    for (let i = 1; i <= 7; i++) { const d = somaDias(data, -i); if (dias.includes(diaSemana(d))) return { data: d, turno: 'fechamento' }; }
    return null;
  }

  async function estado(pessoa, q) {
    const c = await config(), dia = hoje(), min = minutos(hora(agora().getTime()));
    const data = q.get('data') || dia;
    if (!/^\d{4}-\d{2}-\d{2}$/.test(data) || Number.isNaN(Date.parse(data)) || data > dia) throw new Erro(400, 'Data inválida.');
    // Sem turno escolhido: abre no fechamento a partir de 4 horas antes do horário limite dele.
    const turno = TURNOS.includes(q.get('turno')) ? q.get('turno') : (min >= minutos(c.limite_fechamento) - 240 ? 'fechamento' : 'abertura');
    const limite = c['limite_' + turno];
    const ant = data === dia ? anterior(data, turno, c.dias) : null;
    const esquecidas = ant ? (await listar(ant.data, ant.turno)).filter(t => !t.quando).map(t => t.texto) : [];
    return { loja: c.loja, config: c, setores: SETORES, eu: { id: pessoa.id, nome: pessoa.nome, gerente: !!pessoa.gerente }, hoje: dia, data, turno, limite,
      faltam_min: data === dia ? minutos(limite) - min : null, aberta: c.dias.includes(diaSemana(data)),
      tarefas: await listar(data, turno), anterior: esquecidas.length ? { ...ant, tarefas: esquecidas } : null };
  }

  async function criarPessoa(nome, pin, gerente, b = db) {
    nome = texto(nome, 'nome', 40); validarPin(pin, gerente);
    const sal = randomBytes(16).toString('hex');
    const [p] = await b.todos('INSERT INTO pessoas(nome,chave,gerente,sal,pin) VALUES(?,?,?,?,?) ON CONFLICT DO NOTHING RETURNING id', [nome, chaveNome(nome), gerente ? 1 : 0, sal, hashPin(pin, sal)]);
    if (!p) throw new Erro(409, 'Já existe alguém com esse nome. Use também o sobrenome.');
    return p.id;
  }
  const cookie = (valor, idade) => `sessao=${valor}; HttpOnly; SameSite=Strict; Path=/; Max-Age=${idade}`;
  async function abrirSessao(id, req) {
    const token = randomBytes(32).toString('base64url'), t = agora().getTime();
    await todos('DELETE FROM sessoes WHERE expira<?', t);
    await todos('INSERT INTO sessoes(token,pessoa_id,expira) VALUES(?,?,?)', hashToken(token), id, t + SESSAO_DIAS * 864e5);
    req.cookieNovo = cookie(token, SESSAO_DIAS * 86400) + (req.seguro ? '; Secure' : '');
  }
  const tokenDe = req => /(?:^|;\s*)sessao=([\w-]+)/.exec(req.cookie || '')?.[1];
  const quemE = async req => { const t = tokenDe(req); return t ? um('SELECT p.id, p.nome, p.gerente FROM sessoes s JOIN pessoas p ON p.id=s.pessoa_id WHERE s.token=? AND s.expira>? AND p.ativo=1', hashToken(t), agora().getTime()) : null; };

  async function entrar(b, req) {
    const nome = texto(b.nome, 'nome', 40), t = agora().getTime();
    const p = await um('SELECT id, sal, pin FROM pessoas WHERE chave=? AND ativo=1', chaveNome(nome));
    const falha = () => new Erro(401, 'Nome ou senha incorretos.');
    if (typeof b.pin !== 'string' || b.pin.length > 10) throw falha();
    if (!p) { hashPin(b.pin, 'x'); throw falha(); }
    // Conta a tentativa e já bloqueia ANTES de conferir, numa operação só: tentativas simultâneas não escapam do limite.
    // A cada 5 erros: 15 minutos, depois 1 hora, depois 24 horas.
    const [conta] = await todos(`UPDATE pessoas SET erros=erros+1, bloqueado_ate=CASE WHEN (erros+1)%5<>0 THEN 0
      ELSE CAST(? AS BIGINT) + (CASE (erros+1)/5 WHEN 1 THEN 900000 WHEN 2 THEN 3600000 ELSE 86400000 END) END
      WHERE id=? AND bloqueado_ate<=? RETURNING erros`, t, p.id, t);
    if (!conta) throw new Erro(429, 'Muitas tentativas erradas. Espere pelo menos 15 minutos ou peça uma senha nova ao gerente.');
    if (!timingSafeEqual(Buffer.from(hashPin(b.pin, p.sal)), Buffer.from(p.pin))) throw falha();
    await todos('UPDATE pessoas SET erros=0, bloqueado_ate=0 WHERE id=?', p.id);
    await abrirSessao(p.id, req);
    return { ok: true };
  }

  async function instalar(b, req) {
    if (await instalado()) throw new Erro(409, 'O sistema já foi configurado.');
    const certo = await codigo();
    if (!certo || String(b.codigo ?? '').trim() !== certo) throw new Erro(403, 'Código de instalação incorreto.');
    const loja = texto(b.loja, 'nome do mercado', 60);
    const id = await db.transacao(async tx => {
      const novo = await criarPessoa(b.nome, b.pin, true, tx);
      await gravarConfig(tx, 'loja', loja);
      await tx.todos("DELETE FROM config WHERE chave='codigo_instalacao'", []);
      for (const [turno, setor, t, dica] of TAREFAS_PADRAO) await tx.todos('INSERT INTO tarefas(turno,setor,texto,dica,desde) VALUES(?,?,?,?,?)', [turno, setor, t, dica, hoje()]);
      return novo;
    });
    await abrirSessao(id, req);
    return { ok: true };
  }

  async function marcar(eu, b) {
    const dia = hoje();
    // A tela pode ter ficado aberta desde ontem: não deixa marcar no dia errado.
    if (b.data !== dia) throw new Erro(409, 'O dia virou. A lista foi atualizada.');
    const t = await um('SELECT id FROM tarefas WHERE id=? AND desde<=? AND ate IS NULL', Number.isInteger(b.id) ? b.id : 0, dia);
    if (!t) throw new Erro(404, 'Essa tarefa foi removida da lista.');
    if (b.feito) await todos('INSERT INTO marcas(data,tarefa_id,pessoa_id,quando) VALUES(?,?,?,?) ON CONFLICT DO NOTHING', dia, t.id, eu.id, agora().getTime());
    else {
      const m = await um('SELECT pessoa_id FROM marcas WHERE data=? AND tarefa_id=?', dia, t.id);
      if (m && m.pessoa_id !== eu.id && !eu.gerente) throw new Erro(403, 'Só quem marcou ou o gerente pode desmarcar.');
      await todos('DELETE FROM marcas WHERE data=? AND tarefa_id=?', dia, t.id);
    }
    return { ok: true };
  }

  function dadosTarefa(b) {
    if (!TURNOS.includes(b.turno)) throw new Erro(400, 'Escolha abertura ou fechamento.');
    if (!SETORES.includes(b.setor)) throw new Erro(400, 'Escolha um setor.');
    return [b.turno, b.setor, texto(b.texto, 'tarefa', 140), texto(b.dica, 'dica', 200, false)];
  }

  async function salvarConfig(b) {
    const hm = v => { if (!/^([01]\d|2[0-3]):[0-5]\d$/.test(v)) throw new Erro(400, 'Horário inválido.'); return v; };
    if (!Array.isArray(b.dias) || !b.dias.length || !b.dias.every(d => Number.isInteger(d) && d >= 0 && d <= 6)) throw new Erro(400, 'Marque pelo menos um dia de funcionamento.');
    const novo = { loja: texto(b.loja, 'nome do mercado', 60), limite_abertura: hm(b.limite_abertura), limite_fechamento: hm(b.limite_fechamento), dias: b.dias };
    for (const [k, v] of Object.entries(novo)) await gravarConfig(db, k, v);
    return { ok: true };
  }

  async function rota(req, b) {
    const r = `${req.metodo} ${req.caminho.replace(/\/\d{1,9}$/, '/:id')}`, id = Number(/\/(\d{1,9})$/.exec(req.caminho)?.[1]);
    if (r === 'GET /api/inicio') return { instalado: await instalado(), logado: !!(await quemE(req)), loja: (await config()).loja };
    if (r === 'POST /api/instalar') return instalar(b, req);
    if (r === 'POST /api/entrar') return entrar(b, req);

    const eu = await quemE(req);
    if (!eu) throw new Erro(401, 'Entre com seu nome e senha.');
    if (r === 'GET /api/estado') return estado(eu, req.busca);
    if (r === 'POST /api/marcar') return marcar(eu, b);
    if (r === 'POST /api/sair') {
      await todos('DELETE FROM sessoes WHERE token=?', hashToken(tokenDe(req)));
      req.cookieNovo = cookie('', 0);
      return { ok: true };
    }

    if (!eu.gerente) throw new Erro(403, 'Só o gerente pode fazer isso.');
    const existe = async tabela => { if (!(await um(`SELECT 1 AS x FROM ${tabela} WHERE id=?`, id))) throw new Erro(404, 'Não encontrado.'); };
    switch (r) {
      case 'PUT /api/config': return salvarConfig(b);
      case 'POST /api/tarefas': await todos('INSERT INTO tarefas(turno,setor,texto,dica,desde) VALUES(?,?,?,?,?)', ...dadosTarefa(b), hoje()); return { ok: true };
      case 'PUT /api/tarefas/:id': await existe('tarefas'); await todos('UPDATE tarefas SET turno=?,setor=?,texto=?,dica=? WHERE id=?', ...dadosTarefa(b), id); return { ok: true };
      case 'DELETE /api/tarefas/:id': await existe('tarefas'); await todos('UPDATE tarefas SET ate=? WHERE id=? AND ate IS NULL', hoje(), id); return { ok: true };
      case 'GET /api/historico': return (await todos(`SELECT m.data, t.turno, t.setor, t.texto, p.nome, m.quando FROM marcas m
        JOIN tarefas t ON t.id=m.tarefa_id JOIN pessoas p ON p.id=m.pessoa_id ORDER BY m.data, m.quando`)).map(l => ({ ...l, quando: undefined, hora: hora(Number(l.quando)) }));
      case 'GET /api/equipe': return (await todos('SELECT id,nome,gerente FROM pessoas WHERE ativo=1')).sort((x, y) => x.nome.localeCompare(y.nome, 'pt-BR'));
      case 'POST /api/equipe': await criarPessoa(b.nome, b.pin, !!b.gerente); return { ok: true };
      case 'PUT /api/equipe/:id': {
        await existe('pessoas');
        const p = await um('SELECT gerente FROM pessoas WHERE id=?', id), sal = randomBytes(16).toString('hex');
        validarPin(b.pin, p.gerente);
        await todos('UPDATE pessoas SET sal=?,pin=?,erros=0,bloqueado_ate=0 WHERE id=?', sal, hashPin(b.pin, sal), id);
        await todos('DELETE FROM sessoes WHERE pessoa_id=? AND token<>?', id, hashToken(tokenDe(req)));
        return { ok: true };
      }
      case 'DELETE /api/equipe/:id':
        await existe('pessoas');
        if (id === eu.id) throw new Erro(400, 'Você não pode remover a si mesmo.');
        await todos('UPDATE pessoas SET ativo=0 WHERE id=?', id); await todos('DELETE FROM sessoes WHERE pessoa_id=?', id);
        return { ok: true };
    }
    throw new Erro(404, 'Não encontrado.');
  }

  function lerCorpo(req) {
    if (req.metodo === 'GET') return {};
    if (!/^application\/json/.test(req.tipo || '')) throw new Erro(415, 'Formato inválido.');
    if (req.corpo.length > LIMITE_CORPO) throw new Erro(413, 'Dados grandes demais.');
    try { const j = JSON.parse(req.corpo || '{}'); if (j && typeof j === 'object') return j; } catch { /* cai no erro abaixo */ }
    throw new Erro(400, 'Dados inválidos.');
  }

  // req: { metodo, caminho, busca, cookie, tipo, corpo, seguro }
  async function responder(req) {
    try {
      const saida = await rota(req, lerCorpo(req));
      return { status: 200, corpo: JSON.stringify(saida), cookie: req.cookieNovo };
    } catch (e) {
      if (!e.status) console.error(e);
      return { status: e.status || 500, corpo: JSON.stringify({ erro: e.status ? e.message : 'Algo deu errado no servidor. Tente de novo.' }) };
    }
  }
  return { responder, instalado };
}
