# Checklist do mercado

Checklist de abertura e fechamento para a equipe marcar pelo celular. Cada item mostra quem fez e a que horas.

## Como evita tarefa esquecida

- Mostra quantas tarefas faltam e quanto tempo resta até o prazo.
- O fechamento avisa o que ficou da abertura, e a abertura avisa o que ficou do último fechamento.
- Um botão monta a mensagem de pendências para enviar no WhatsApp.
- As telas abertas se atualizam sozinhas a cada 20 segundos.

O sistema não envia notificação com o celular fechado.

## Como ligar no computador da loja

1. Instale o [Node.js](https://nodejs.org) 22.13 ou mais novo no computador da loja.
2. Abra o terminal nesta pasta e rode `npm start`. Não há mais nada para instalar.
3. O terminal mostra o endereço e o **código de instalação**. Abra o endereço, digite o código e crie o gerente.
4. Em **Gerenciar**, cadastre a equipe, ajuste as tarefas e os horários.
5. Nos celulares, no mesmo Wi-Fi, abra o endereço "No celular" e entre com nome e senha.

O computador precisa ficar ligado. Se o celular não abrir, libere o Node.js no firewall do computador.

## Versão na internet

No ar em https://checklist-mercado-lista.netlify.app

- **Netlify** serve a pasta `public/` e encaminha `/api/*` para o Supabase (`netlify.toml`).
- **Supabase** roda `nuvem/funcao.ts` (Edge Function `checklist`) e guarda os dados no esquema `checklist`.
- As regras estão em `nucleo.js`, o mesmo arquivo usado no computador da loja.

A Edge Function importa o código deste repositório fixado em um commit. Depois de mudar `nucleo.js`, `tarefas-padrao.js` ou `nuvem/`, publique a função de novo apontando para o commit novo. Depois de mudar `public/`, publique o site no Netlify.

O plano gratuito do Supabase não tem backup diário e pode pausar projetos parados. Em **Gerenciar > Histórico**, baixe a planilha de vez em quando.

## Opções do servidor próprio

| Variável | Para quê | Padrão |
|---|---|---|
| `PORT` | Porta | `3000` |
| `PASTA_DADOS` | Pasta do banco de dados | `dados/` |
| `FUSO` | Fuso horário | `America/Sao_Paulo` |

## Backup

No computador da loja, pare o sistema e copie a pasta `dados/` inteira.

## Regras

- O dia vira às 04:00: um fechamento marcado à 00:30 conta no dia anterior.
- Só dá para marcar no dia; dias anteriores são só para consulta.
- Só quem marcou, ou um gerente, pode desmarcar.
- Tarefa removida continua aparecendo nos dias anteriores. Texto editado muda também nos dias anteriores.
- Cinco senhas erradas bloqueiam a pessoa por 15 minutos; se continuar, por 1 hora e depois 24 horas. Gerente pode criar uma senha nova.

## Fontes das tarefas

- [RDC 216/2004, Anvisa](https://bvsms.saude.gov.br/bvs/saudelegis/anvisa/2004/res0216_15_09_2004.html), itens 4.7.2, 4.7.4 e 4.7.6: recebimento, produtos vencidos e armazenamento. A norma é de serviços de alimentação; aqui serve como referência de boa prática.
- [NR-23, Ministério do Trabalho](https://www.gov.br/trabalho-e-emprego/pt-br/acesso-a-informacao/participacao-social/conselhos-e-orgaos-colegiados/comissao-tripartite-partitaria-permanente/arquivos/normas-regulamentadoras/nr-23-atualizada-2022.pdf), itens 23.3.4.1 e 23.3.5: saídas de emergência.

As demais tarefas são rotina comum de loja, sem norma específica. Revise com sua equipe e consulte a vigilância sanitária da sua cidade.

## Testes

`npm test` usa SQLite. Para testar também com Postgres: `npm install` e `TESTE_PG=postgres://... npm test` (apaga o esquema `checklist` do banco indicado).
