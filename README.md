# Minha Vida

Organizador pessoal que junta tudo num app só:

- **Hoje**: o resumo do dia.
- **Agenda**: integrada ao Google Agenda.
- **Tarefas**
- **Notas**: com grupos.
- **Finanças**: lançamentos, contas fixas, Open Finance pela Pluggy, investimentos com previsão de IR.
- **Hábitos**: força, sequência e mapa do ano.
- **Estudos**: cards com repetição espaçada (FSRS-5), otimização em Web Worker, importação e estatísticas.
- **Zenless Zone Zero (ZZZ)**: catálogo, sincronização com a HoYoLAB, equipes, farm diário e histórico de sinais.

É um **PWA**: instala no celular e no computador e abre sem internet. Roda num **Cloudflare Worker** com banco **D1**. O login é com **Google**.

- **No ar:** https://minha-vida.minha-vida-app.workers.dev
- **Uso pessoal:** a primeira conta Google que entra vira a dona, e todas as outras são recusadas.
- **Idioma:** a interface, os comentários e a documentação são em português do Brasil.

---

## Começo rápido

**Pré-requisitos:**
- Node 24 ou mais novo.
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

Desde 23/12/2026 o servidor roda no notebook. No ramo `nativo`, com o OK do dono:

1. Suba a versão em `public/sw.js` (`const V = 'mv-vN'`), se a parte web mudou.
2. Faça o commit e rode `servidor/instalar.sh`: ele testa, instala, confere a versão que respondeu e volta sozinho se algo falhar.

Guia: `docs/nativo/OPERACAO.md`. O `npm run deploy` está desligado, porque poria o servidor antigo no ar.

> **Regra nº 1:** edite em **`src/client/`**, **`src/shared/`** e **`src/`**. A pasta **`dist/`** é **gerada** pelo Vite (`npm run build`) e qualquer edição nela se perde.

---

## Mapa do repositório

```
src/
  client/         app do navegador (empacotado pelo Vite para dist/)
    index.html    casca HTML sem script nem estilo embutido (CSP estrita)
    main.js       ponto de entrada: inicializa os módulos na ordem certa
    api.js        ponte app ↔ servidor (conta(), MV, MVStore em IndexedDB, fila offline, login)
    styles/       app.css (identidade visual Estandarte)
    app/          24 módulos do app + fsrs-worker.ts (Web Worker da otimização FSRS)
  shared/         código compartilhado em TypeScript estrito (mods, merge3, categorias, taxas, fsrs-opt)
  worker.js       servidor: login Google, API de dados, Google Agenda, rotas do banco/ZZZ, avisos da Pluggy, crons
  store.js        persistência no D1 (docs + tabelas próprias tx_items, card_items, hist_items)
  bank.js         Open Finance pela Pluggy (somente leitura) e taxas do Banco Central
  zzz.js          sincronização Zenless Zone Zero (HoYoLAB Battle Chronicle e histórico de sinais)
  http.js         HttpError (erro com status e código)
public/           arquivos estáticos copiados pelo Vite para dist/
  sw.js           service worker (cache offline; o Vite preenche ASSETS e o hash de versão)
  manifest.webmanifest, icons/, privacidade.html, privacidade.css, _headers, zzz/
dist/             GERADO pelo Vite (servido como assets do Worker; fora do git)
migrations/       esquema do D1 (aplicado com wrangler d1 migrations apply)
tools/
  check.mjs       confere build, CSP, sintaxe, service worker e TypeScript (`tsc --noEmit`)
  zzz-dados.mjs   atualiza o catálogo e imagens do ZZZ a partir da Hakushin e Enka
  test/           testes de unidade com node:test (incluindo SQLite real via node:sqlite)
  dev/            testes de ponta a ponta com Edge sem janela + gerador de dados simulados
extras/
  pluggy-mcp/     servidor MCP local (v1, legado). Hoje é opcional
docs/             documentação de handover (abaixo)
vite.config.js    configuração do Vite e plugin que injeta os hashes no sw.js
tsconfig.json     configuração do TypeScript estrito (src/shared/ e Web Worker)
wrangler.jsonc    configuração do Worker (D1, crons, assets em ./dist)
.dev.vars.example modelo das variáveis secretas (o .dev.vars real fica fora do git)
CLAUDE.md         regras do projeto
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

1. **Edite em `src/client/`, `src/shared/` e `src/`**, nunca em `dist/`. Depois rode `npm run build`, `npm run check` e `npm test`.
2. **Suba `V` em `public/sw.js` a cada publicação.** O build acrescenta o hash dos arquivos automaticamente, mas o número `mv-vN` marca a versão humana.
3. **Segredos nunca entram no git.** `.dev.vars`, `secrets/` e `config.env` estão no `.gitignore`. Na nuvem, use `wrangler secret put`.
4. **Módulo de dados novo** entra uma única vez em `src/shared/mods.ts` (usado pelo app e pelo servidor).
5. **Tamanho dos dados:** `tx`, `cards` e `hist` moram em tabelas próprias no D1 (linha por item, aceitando até 8 MB por envio); os demais módulos seguem no teto de 1,9 MB por documento em `docs`.
6. **Acentos:** no Windows, não salve arquivos do projeto com PowerShell `Set-Content`/`Out-File`, que gravam em ANSI ou com BOM e estragam os acentos. Use o editor ou node.
