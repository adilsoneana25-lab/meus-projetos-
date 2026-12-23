// Adapta uma conexão do pacote "postgres" ao formato que o nucleo.js espera.
export function bancoPostgres(sql) {
  const adaptar = c => ({ todos: (q, p) => { let n = 0; return c.unsafe(q.replace(/\?/g, () => `$${++n}`), p); } });
  return { ...adaptar(sql), transacao: fn => sql.begin(tx => fn(adaptar(tx))) };
}
// Os números de 64 bits usados aqui (ids e horários) cabem com folga em Number.
export const OPCOES = { max: 2, idle_timeout: 20, prepare: false, connection: { search_path: 'checklist' },
  types: { bigint: { to: 20, from: [20], parse: Number, serialize: String } } };
