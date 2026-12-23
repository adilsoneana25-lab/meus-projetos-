// Edge Function do Supabase. O Netlify encaminha /api/* para cá (ver netlify.toml).
// A autenticação é do próprio sistema (nome, senha e cookie de sessão), por isso roda com verify_jwt desligado.
import postgres from 'npm:postgres@3.4.7';
import { criarNucleo } from '../nucleo.js';
import { bancoPostgres, OPCOES } from './banco-postgres.js';

const db = bancoPostgres(postgres(Deno.env.get('SUPABASE_DB_URL')!, OPCOES));
const codigo = async () => (await db.todos("SELECT valor FROM config WHERE chave='codigo_instalacao'", []))[0]?.valor;
const nucleo = criarNucleo({ db, codigo });

Deno.serve(async (req: Request) => {
  const url = new URL(req.url);
  const r = await nucleo.responder({
    metodo: req.method,
    caminho: '/api' + url.pathname.replace(/^(\/functions\/v1)?\/checklist/, ''),
    busca: url.searchParams,
    cookie: req.headers.get('cookie'),
    tipo: req.headers.get('content-type'),
    corpo: await req.text(),
    seguro: true,
  });
  const headers = new Headers({ 'Content-Type': 'application/json; charset=utf-8', 'Cache-Control': 'no-store' });
  if (r.cookie) headers.set('Set-Cookie', r.cookie);
  return new Response(r.corpo, { status: r.status, headers });
});
