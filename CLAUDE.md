# Minha Vida: instruções para o Claude Code

- **Idioma:** responda e escreva sempre em **português do Brasil**: interface, comentários, commits e docs.
- **Primeiro, leia `README.md`** e, conforme a tarefa, `docs/ARQUITETURA.md`, `docs/DADOS.md`, `docs/FUNCIONALIDADES.md`, `docs/OPERACAO.md` e `docs/DECISOES.md`.

## Regras do projeto

- **Onde editar:** o app é editado em `src/app.html`. O `public/index.html` é gerado por `node tools/build.mjs` e nunca é editado à mão.
- **Depois de mudar:** `npm run build`, depois `npm run check`.
- **Publicar:**
  1. Suba `const V = 'mv-vN'` em `public/sw.js`.
  2. Rode `npm run deploy`.
  - Publicar é uma ação externa: só com o OK do dono.
- **Módulo de dados novo:** entra em `MODS` no `src/app.html` **e** no `src/worker.js`.
- **Segredos:**
  - `.dev.vars`, `secrets/` e `config.env` nunca vão para o git e nunca são impressos nem colados no chat;
  - leia esses arquivos só por programa;
  - envie à Cloudflare com `npx wrangler secret put`.
- **Encoding:** não salve arquivos do projeto com PowerShell `Set-Content`/`Out-File`, porque estraga os acentos. Use Edit/Write ou node.
- **Testes com navegador:** Edge sem janela (headless) na porta 9333, com perfil descartável e `--disable-extensions --disable-sync`. Apague o perfil no fim. Os detalhes estão em `docs/OPERACAO.md`.
- **Comandos bloqueados:** não rode `wrangler dev --remote`.

## Produto

- **Uso:** o app é pessoal, de **um dono só**.
- **Identidade visual:** é própria. Não copie a aparência de outros produtos.
- **Ícones:** os ícones são SVG próprios. Nada de emoji na interface.
- **Mascote:** não incorpore arte de personagens de terceiros. Exceção autorizada pelo dono: imagens de agentes, motores, bangboos e materiais de Zenless Zone Zero ficam liberadas na aba ZZZ, para uso pessoal.
- **Escrever a resposta (Estudos):** o dono pediu que **não** haja veredito automático; a nota é escolhida nos botões.
