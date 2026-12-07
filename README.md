# Minha Vida

Organizador pessoal que junta tudo num app só:

- **Hoje**: o resumo do dia.
- **Agenda**: integrada ao Google Agenda.
- **Tarefas**
- **Notas**: com grupos.
- **Finanças**: lançamentos, contas fixas, Open Finance pela Pluggy, investimentos com previsão de IR.
- **Hábitos**: força, sequência e mapa do ano.
- **Estudos**: cards com repetição espaçada (FSRS), importação e estatísticas.

É um **PWA**: instala no celular e no computador e abre sem internet. Roda num **Cloudflare Worker** com banco **D1**. O login é com **Google**.

- **No ar:** https://minha-vida.minha-vida-app.workers.dev
- **Uso pessoal:** a primeira conta Google que entra vira a dona, e todas as outras são recusadas.
- **Idioma:** a interface, os comentários e a documentação são em português do Brasil.

---

## Começo rápido

**Pré-requisitos:**
- Node 20 ou mais novo.
- Uma conta Cloudflare com o wrangler logado (`npx wrangler login`).

### Rodar no computador

1. Instale e prepare o banco local:

```powershell
npm install
copy .dev.vars.example .dev.vars
npx wrangler d1 migrations apply minha-vida --local
npm run dev
```

2. Preencha o `.dev.vars`. Para testar sem Google, basta `DEV_LOGIN=1`.
3. Abra http://127.0.0.1:8787/auth/dev, que entra sem Google (só funciona em localhost com `DEV_LOGIN=1`).

### Publicar

1. Suba a versão em `public/sw.js` (`const V = 'mv-vN'`) e salve.
2. Rode:

```powershell
npm run deploy
```

O `npm run deploy` faz três coisas: gera `public/index.html` a partir de `src/app.html`, confere a sintaxe e publica com `wrangler deploy`.

> **Regra nº 1:** o app é editado em **`src/app.html`**. O `public/index.html` é **gerado** pelo build e qualquer edição nele se perde.

---

## Mapa do repositório

```
src/
  app.html        o app inteiro (HTML + CSS + JS num arquivo só, ~3.400 linhas). É o arquivo que você edita.
  worker.js       servidor: login Google, API de dados, Google Agenda, rotas do banco, avisos da Pluggy, cron
  bank.js         Open Finance pela Pluggy: busca, categoriza, grava; taxas do Banco Central
  http.js         HttpError (erro com status e código)
public/           o que o Worker serve como arquivos estáticos
  index.html      GERADO por tools/build.mjs a partir de src/app.html
  api.js          ponte app ↔ servidor (imita window.claude), fila offline, merge de 3 vias, tela de login
  sw.js           service worker (cache do app para abrir offline). Suba a versão V a cada publicação
  manifest.webmanifest, icons/, privacidade.html, _headers
migrations/       esquema do D1 (aplicado com wrangler d1 migrations apply)
tools/
  build.mjs       gera public/index.html (trocas exatas; para se uma troca não achar o trecho)
  check.mjs       confere a sintaxe de tudo o que vai para o ar
  dev/            testes de ponta a ponta com Edge sem janela + gerador de dados simulados
extras/
  pluggy-mcp/     servidor MCP local (v1, quando o app rodava dentro do Claude). Hoje é opcional
docs/             documentação de handover (abaixo)
wrangler.jsonc    configuração do Worker (D1, cron, assets)
.dev.vars.example modelo das variáveis secretas (o .dev.vars real fica fora do git)
CLAUDE.md         regras do projeto para sessões do Claude Code
```

## Documentação

| Documento | O que tem |
|---|---|
| [docs/ARQUITETURA.md](docs/ARQUITETURA.md) | Como as peças se encaixam: Worker, D1, ponte `api.js`, sincronização, offline, banco, segurança |
| [docs/DADOS.md](docs/DADOS.md) | Modelo de dados: tabelas do D1, cada documento (formato dos itens), chaves do navegador |
| [docs/FUNCIONALIDADES.md](docs/FUNCIONALIDADES.md) | Cada tela e suas regras (onde mora no código, nomes das funções) |
| [docs/OPERACAO.md](docs/OPERACAO.md) | Montar do zero, segredos, publicar, testar, contas externas, problemas comuns e recuperação |
| [docs/DECISOES.md](docs/DECISOES.md) | Histórico de versões, decisões tomadas e por quê, armadilhas conhecidas, ideias pendentes |

## Regras de ouro

1. **Edite `src/app.html`**, nunca `public/index.html`. Depois rode `npm run build`.
2. **Suba `V` em `public/sw.js` a cada publicação.** Sem isso, os aparelhos continuam com o app antigo no cache.
3. **Segredos nunca entram no git.** `.dev.vars`, `secrets/` e `config.env` estão no `.gitignore`. Na nuvem, use `wrangler secret put`.
4. **Módulo de dados novo** precisa entrar em `MODS` nos dois lados: em `src/app.html` e em `src/worker.js`. Se faltar no worker, o servidor recusa com 400.
5. **Cada documento tem no máximo 1,9 MB** (limite do `PUT /api/docs/:mod`). Os históricos grandes têm poda (`hTrim`).
6. **Acentos:** no Windows, não salve arquivos do projeto com PowerShell `Set-Content`/`Out-File`, que gravam em ANSI ou com BOM e estragam os acentos. Use o editor ou node.
