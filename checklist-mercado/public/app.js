const app = document.getElementById('app'), aviso = document.getElementById('aviso');
const NOMES = { abertura: 'Abertura', fechamento: 'Fechamento' };
const SEMANA = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];
let s = null, turno = '', data = '', tela = 'lista', pedido = 0;

// Cria elementos sempre como texto, nunca como HTML, para nomes e tarefas digitados serem seguros.
function h(tag, props = {}, ...filhos) {
  const [nome, ...classes] = tag.split('.');
  const el = document.createElement(nome);
  if (classes.length) el.className = classes.join(' ');
  for (const [k, v] of Object.entries(props)) {
    if (k.startsWith('on')) el.addEventListener(k.slice(2), v);
    else if (v === true) el.setAttribute(k, '');
    else if (v !== false && v != null) el.setAttribute(k, v);
  }
  el.append(...filhos.flat().filter(f => f != null && f !== false));
  return el;
}

async function api(metodo, rota, corpo) {
  let r;
  try {
    r = await fetch('/api/' + rota, { method: metodo, headers: corpo ? { 'Content-Type': 'application/json' } : {}, body: corpo && JSON.stringify(corpo) });
  } catch { throw new Error('Sem conexão. Nada foi salvo; tente de novo.'); }
  const j = await r.json().catch(() => ({}));
  if (!r.ok) { const e = new Error(j.erro || 'O sistema não respondeu. Tente de novo.'); e.status = r.status; throw e; }
  return j;
}

let tempoAviso;
function avisar(msg) {
  aviso.textContent = msg; aviso.classList.add('vis');
  clearTimeout(tempoAviso); tempoAviso = setTimeout(() => aviso.classList.remove('vis'), 5000);
}
function tratar(e) { if (e.status === 401) { s = null; return iniciar(); } avisar(e.message); }

const dataLonga = d => new Intl.DateTimeFormat('pt-BR', { weekday: 'long', day: 'numeric', month: 'long', timeZone: 'UTC' }).format(new Date(d + 'T12:00:00Z'));
const mudaDia = (d, n) => new Date(Date.parse(d + 'T12:00:00Z') + n * 864e5).toISOString().slice(0, 10);
const duracao = m => m < 60 ? `${m} min` : `${Math.floor(m / 60)} h${m % 60 ? ` ${m % 60} min` : ''}`;
const plural = (n, um, varios) => `${n} ${n === 1 ? um : varios}`;

function campo(rotulo, props, nota) { return h('label', {}, rotulo, h('input', { required: true, ...props }), nota && h('small', {}, nota)); }
function formulario(campos, botao, enviar) {
  const erro = h('p.erro', { role: 'alert' }), btn = h('button.btn.forte', { type: 'submit' }, botao);
  const f = h('form', { onsubmit: async ev => {
    ev.preventDefault(); erro.textContent = ''; btn.disabled = true;
    try { await enviar(Object.fromEntries(new FormData(f)), f); } catch (e) { erro.textContent = e.message; }
    btn.disabled = false;
  } }, ...campos, erro, btn);
  return f;
}
const senha = (rotulo, novo, nota) => campo(rotulo, { name: 'pin', type: 'password', inputmode: 'numeric', autocomplete: novo ? 'new-password' : 'current-password', maxlength: 10 }, nota);

async function iniciar() {
  document.body.className = '';
  let i;
  try { i = await api('GET', 'inicio'); }
  catch (e) { app.replaceChildren(h('div.entrada', {}, h('header', {}, h('p.placar', {}, 'Sem conexão')), h('p', {}, e.message), h('button.btn.forte', { onclick: iniciar }, 'Tentar de novo'))); return; }
  if (i.logado) { tela = 'lista'; return atualizar(); }
  const moldura = (titulo, sub, ...f) => app.replaceChildren(h('div.entrada', {}, h('header', {}, h('h1.placar', {}, titulo), h('p.prazo', {}, sub)), ...f));
  if (!i.instalado) return moldura('Configurar o checklist', 'Só na primeira vez.', formulario([
    campo('Código de instalação', { name: 'codigo', inputmode: 'numeric', autocomplete: 'off' }, 'Você recebeu este código ao instalar o sistema.'),
    campo('Nome do mercado', { name: 'loja', maxlength: 60 }),
    campo('Seu nome (gerente)', { name: 'nome', maxlength: 40, autocomplete: 'username' }),
    senha('Crie sua senha', true, 'De 6 a 10 números.'),
  ], 'Começar', async d => { await api('POST', 'instalar', d); iniciar(); }));
  moldura(i.loja, 'Checklist de abertura e fechamento', formulario([
    campo('Seu nome', { name: 'nome', maxlength: 40, autocomplete: 'username', value: localStorage.getItem('nome') }),
    senha('Senha', false),
  ], 'Entrar', async d => { await api('POST', 'entrar', d); localStorage.setItem('nome', d.nome); iniciar(); }),
  h('p.nota', {}, 'Esqueceu a senha? O gerente cria uma nova em Gerenciar.'));
}

async function atualizar(silencioso, semTravar) {
  const n = ++pedido, main = document.querySelector('main');
  // Enquanto a outra lista carrega, não deixa tocar na que ainda está na tela.
  if (main && !silencioso && !semTravar) main.inert = true;
  try {
    const novo = await api('GET', `estado?${new URLSearchParams({ data, turno })}`);
    if (n !== pedido) return; // chegou uma resposta mais nova
    const mudou = JSON.stringify(novo) !== JSON.stringify(s);
    s = novo; turno = s.turno;
    if (tela === 'lista' && (mudou || !silencioso)) desenharLista();
  } catch (e) { if (!silencioso || e.status === 401) { if (n === pedido) { if (main) main.inert = false; tratar(e); } } }
}

function topo(...f) {
  return h('header', {}, h('div.miolo', {}, h('div.linha', {}, h('h1', {}, s.loja), h('div', {},
    s.eu.gerente && h('button.topo-btn', { onclick: () => { if (tela === 'lista') { tela = 'gerenciar'; desenharGerencia(); } else { tela = 'lista'; atualizar(); } } }, tela === 'lista' ? 'Gerenciar' : 'Voltar à lista'),
    h('button.topo-btn', { onclick: async () => { try { await api('POST', 'sair', {}); s = null; turno = data = ''; iniciar(); } catch (e) { tratar(e); } } }, `Sair (${s.eu.nome.split(' ')[0]})`))), ...f));
}

function icone() {
  const ns = 'http://www.w3.org/2000/svg', svg = document.createElementNS(ns, 'svg'), p = document.createElementNS(ns, 'path');
  svg.setAttribute('viewBox', '0 0 20 20'); p.setAttribute('d', 'M4 10.5l4 4L16.5 5.5'); p.setAttribute('fill', 'none'); p.setAttribute('stroke', 'currentColor'); p.setAttribute('stroke-width', '3');
  svg.append(p); return svg;
}

function desenharLista() {
  document.body.className = s.turno;
  document.querySelector('meta[name=theme-color]').content = s.turno === 'abertura' ? '#ffd21f' : '#141b33';
  const total = s.tarefas.length, pend = s.tarefas.filter(t => !t.quando), ehHoje = s.data === s.hoje;
  const atrasado = ehHoje && pend.length > 0 && s.faltam_min < 0;
  const placar = !total ? 'Sem tarefas' : pend.length ? `${pend.length === 1 ? 'Falta' : 'Faltam'} ${plural(pend.length, 'tarefa', 'tarefas')}` : `${NOMES[s.turno]} completa`.replace('Fechamento completa', 'Fechamento completo');
  const prazo = !total ? (ehHoje ? 'O gerente pode incluir em Gerenciar.' : 'Nenhuma lista registrada neste dia.') : !pend.length ? `${total} de ${total} feitas` : !ehHoje ? 'Não foram marcadas neste dia'
    : atrasado ? `Atrasado: o prazo era ${s.limite}` : `Prazo: ${s.limite} (em ${duracao(s.faltam_min)})`;
  const foco = document.activeElement?.dataset?.id;
  const aberto = document.querySelector('details')?.open;

  const porSetor = Map.groupBy ? Map.groupBy(s.tarefas, t => t.setor) : s.tarefas.reduce((m, t) => m.set(t.setor, [...(m.get(t.setor) || []), t]), new Map());
  const cartao = t => h('li', {}, h(`button.tarefa${t.quando ? '.feita' : ''}`, { 'aria-pressed': String(!!t.quando), 'data-id': t.id, disabled: !ehHoje, onclick: ev => marcar(t, ev.currentTarget) },
    h('span.marca', { 'aria-hidden': 'true' }, icone()),
    h('span', {}, h('b', {}, t.texto), t.quando ? h('small', {}, `${t.quem}, às ${t.hora}`) : t.dica && h('small', {}, t.dica))));

  const lembrete = `*${s.loja}: ${NOMES[s.turno].toLowerCase()}*\n${pend.length === 1 ? 'Falta' : 'Faltam'} ${plural(pend.length, 'tarefa', 'tarefas')} (prazo ${s.limite}):\n${pend.map(t => `- ${t.texto}`).join('\n')}`;

  app.replaceChildren(topo(
    h('div.turnos', { role: 'group', 'aria-label': 'Escolha a lista' }, Object.keys(NOMES).map(k => h('button', { 'aria-pressed': String(k === s.turno), onclick: () => { turno = k; atualizar(); } }, NOMES[k]))),
    h('p.placar', {}, placar), h('p.prazo', {}, prazo),
    h('div.barra', { role: 'progressbar', 'aria-label': 'Tarefas feitas', 'aria-valuemin': 0, 'aria-valuemax': total, 'aria-valuenow': total - pend.length }, h('i'))),
  h('main', {}, h('div.miolo', {},
    h('div.dias', {},
      h('button', { 'aria-label': 'Dia anterior', onclick: () => { data = mudaDia(s.data, -1); atualizar(); } }, '‹'),
      h('strong', {}, ehHoje ? `Hoje, ${dataLonga(s.data)}` : dataLonga(s.data)),
      h('button', { 'aria-label': 'Próximo dia', disabled: ehHoje, onclick: () => { data = mudaDia(s.data, 1); if (data === s.hoje) data = ''; atualizar(); } }, '›')),
    !s.aberta && h('p.caixa', {}, 'A loja não abre neste dia da semana.'),
    s.anterior && h('details.caixa.alerta', { open: aberto },
      h('summary', {}, `${plural(s.anterior.tarefas.length, 'tarefa ficou', 'tarefas ficaram')} sem marcar ${s.anterior.turno === 'abertura' ? 'na abertura de hoje' : `no fechamento de ${dataLonga(s.anterior.data)}`}`),
      h('ul', {}, s.anterior.tarefas.map(t => h('li', {}, t)))),
    s.setores.filter(x => porSetor.has(x)).map(nome => {
      const l = porSetor.get(nome), feitas = l.filter(t => t.quando).length;
      return h('section.setor', {}, h('h2', {}, nome, h('span', {}, `${feitas} de ${l.length}`)), h('ul.lista', {}, l.map(cartao)));
    }),
    ehHoje && pend.length > 0 && h('a.btn.forte.cheio', { href: 'https://wa.me/?text=' + encodeURIComponent(lembrete), target: '_blank', rel: 'noopener' }, 'Enviar pendências no WhatsApp'))));
  app.querySelector('.barra i').style.width = (total ? 100 * (total - pend.length) / total : 0) + '%';
  document.title = pend.length ? `(${pend.length}) ${NOMES[s.turno]}` : NOMES[s.turno];
  if (foco) app.querySelector(`[data-id="${foco}"]`)?.focus({ preventScroll: true });
}

async function marcar(t, botao) {
  if (t.quando && !confirm(`Desmarcar "${t.texto}"?`)) return;
  botao.disabled = true; botao.setAttribute('aria-busy', 'true');
  try { await api('POST', 'marcar', { id: t.id, data: s.data, feito: !t.quando }); }
  catch (e) { if (e.status === 409) data = ''; tratar(e); botao.disabled = false; botao.removeAttribute('aria-busy'); if (e.status === 401 || !e.status) return; }
  await atualizar(false, true);
}

// Planilha com tudo o que já foi marcado (abre no Excel e no Google Planilhas).
async function baixarHistorico() {
  try {
    const linhas = await api('GET', 'historico');
    const cel = v => { v = String(v); if (/^[=+\-@]/.test(v)) v = "'" + v; return `"${v.replace(/"/g, '""')}"`; };
    const csv = [['Data', 'Hora', 'Lista', 'Setor', 'Tarefa', 'Quem fez'], ...linhas.map(l => [l.data, l.hora, NOMES[l.turno], l.setor, l.texto, l.nome])].map(l => l.map(cel).join(';')).join('\r\n');
    const url = URL.createObjectURL(new Blob(['\ufeff' + csv], { type: 'text/csv' }));
    h('a', { href: url, download: `checklist-${s.hoje}.csv` }).click();
    setTimeout(() => URL.revokeObjectURL(url), 10000);
  } catch (e) { tratar(e); }
}

let editando = null, filtro = 'abertura';
async function desenharGerencia() {
  let equipe;
  try { [equipe, s] = [await api('GET', 'equipe'), await api('GET', `estado?turno=${filtro}`)]; } catch (e) { tela = 'lista'; return tratar(e); }
  if (tela !== 'gerenciar') return;
  document.body.className = '';
  document.title = 'Gerenciar';
  const feito = async msg => { editando = null; await desenharGerencia(); avisar(msg); };
  const apagar = async (rota, pergunta, msg) => { if (!confirm(pergunta)) return; try { await api('DELETE', rota, {}); await feito(msg); } catch (e) { tratar(e); } };
  const opcoes = (nome, lista, atual) => h('select', { name: nome }, lista.map(([v, r]) => h('option', { value: v, selected: v === atual }, r)));
  const formTarefa = (t, botao, enviar) => formulario([
    h('div.dupla', {}, h('label', {}, 'Lista', opcoes('turno', Object.entries(NOMES), filtro)), h('label', {}, 'Setor', opcoes('setor', s.setores.map(x => [x, x]), t?.setor))),
    campo('Tarefa', { name: 'texto', maxlength: 140, value: t?.texto }),
    campo('Dica (opcional)', { name: 'dica', maxlength: 200, value: t?.dica, required: false }),
  ], botao, enviar);
  const c = s.config;

  app.replaceChildren(topo(h('p.placar', {}, 'Gerenciar')), h('main', {}, h('div.miolo', {},
    h('section.secao', {}, h('h2', {}, 'Equipe'),
      h('ul.lista', {}, equipe.map(p => h('li.item', {}, h('div', {}, p.nome, p.gerente ? h('small', {}, 'Gerente') : null), h('div.acoes', {},
        h('button.btn', { onclick: () => { editando = 'p' + p.id; desenharGerencia(); } }, 'Nova senha'),
        p.id !== s.eu.id && h('button.btn.perigo', { onclick: () => apagar(`equipe/${p.id}`, `Remover ${p.nome}? O que já marcou continua registrado.`, 'Pessoa removida.') }, 'Remover')),
        editando === 'p' + p.id && h('div', {}, formulario([senha(`Nova senha de ${p.nome}`, true, p.gerente ? 'De 6 a 10 números.' : 'De 4 a 10 números.')], 'Salvar senha', async d => { await api('PUT', `equipe/${p.id}`, d); await feito('Senha trocada.'); }))))),
      h('div.caixa', {}, h('h3', {}, 'Adicionar pessoa'), formulario([
        campo('Nome', { name: 'nome', maxlength: 40, autocomplete: 'off' }), senha('Senha', true, 'De 4 a 10 números. Gerente: pelo menos 6.'),
        h('label.check', {}, h('input', { type: 'checkbox', name: 'gerente' }), 'É gerente'),
      ], 'Adicionar pessoa', async d => { await api('POST', 'equipe', { ...d, gerente: !!d.gerente }); await feito('Pessoa adicionada.'); }))),
    h('section.secao', {}, h('h2', {}, 'Tarefas'),
      h('div.turnos', {}, Object.keys(NOMES).map(k => h('button', { 'aria-pressed': String(k === filtro), onclick: () => { filtro = k; editando = null; desenharGerencia(); } }, NOMES[k]))),
      h('div.caixa', {}, h('h3', {}, 'Adicionar tarefa'), formTarefa(null, 'Adicionar tarefa', async d => { await api('POST', 'tarefas', d); filtro = d.turno; await feito('Tarefa adicionada.'); })),
      h('ul.lista', {}, s.setores.flatMap(x => s.tarefas.filter(t => t.setor === x)).map(t => editando === 't' + t.id
        ? h('li.item', {}, h('div', {}, formTarefa(t, 'Salvar tarefa', async d => { await api('PUT', `tarefas/${t.id}`, d); await feito('Tarefa salva.'); })))
        : h('li.item', {}, h('div', {}, t.texto, h('small', {}, t.setor)), h('div.acoes', {},
          h('button.btn', { 'aria-label': `Editar: ${t.texto}`, onclick: () => { editando = 't' + t.id; desenharGerencia(); } }, 'Editar'),
          h('button.btn.perigo', { 'aria-label': `Remover: ${t.texto}`, onclick: () => apagar(`tarefas/${t.id}`, `Remover "${t.texto}" da lista a partir de hoje?`, 'Tarefa removida.') }, 'Remover')))))),
    h('section.secao', {}, h('h2', {}, 'Loja e horários'), h('div.caixa', {}, formulario([
      campo('Nome do mercado', { name: 'loja', maxlength: 60, value: c.loja }),
      h('div.dupla', {}, campo('Prazo da abertura', { name: 'limite_abertura', type: 'time', value: c.limite_abertura }), campo('Prazo do fechamento', { name: 'limite_fechamento', type: 'time', value: c.limite_fechamento })),
      h('fieldset', {}, h('legend', {}, 'Dias em que a loja abre'), h('div.semana', {}, SEMANA.map((d, i) => h('label.check', {}, h('input', { type: 'checkbox', name: 'd' + i, checked: c.dias.includes(i) }), d)))),
    ], 'Salvar horários', async d => { await api('PUT', 'config', { ...d, dias: SEMANA.map((_, i) => i).filter(i => d['d' + i]) }); await feito('Horários salvos.'); }))),
    h('section.secao', {}, h('h2', {}, 'Histórico'), h('p.nota', {}, 'Planilha com tudo o que já foi marcado, quem fez e a hora. Baixe de vez em quando para ter uma cópia.'), h('button.btn', { onclick: baixarHistorico }, 'Baixar planilha')))));
}

setInterval(() => { if (s && tela === 'lista' && !document.hidden) atualizar(true); }, 20000);
document.addEventListener('visibilitychange', () => { if (s && tela === 'lista' && !document.hidden) atualizar(true); });
iniciar();
