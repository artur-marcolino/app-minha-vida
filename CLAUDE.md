# Minha Vida: instruções para o Claude Code

- **Idioma:** responda e escreva sempre em **português do Brasil**: interface, comentários, commits e docs.
- **Primeiro, leia `README.md`** e, conforme a tarefa, `docs/ARQUITETURA.md`, `docs/DADOS.md`, `docs/FUNCIONALIDADES.md`, `docs/OPERACAO.md` e `docs/DECISOES.md`.

## Regras do projeto

- **Autoria:** o autor dos commits é o Artur. Quando a Rami participa, ela entra como coautora, na última linha da mensagem: `Co-authored-by: Rami <372470536+rami-dan10@users.noreply.github.com>`.
- **Onde editar:** o navegador fica em `src/client/` (24 módulos em `app/`, `api.js`, `main.js`, `styles/app.css`, `index.html`), o código compartilhado em TypeScript estrito em `src/shared/` e o Worker em `src/` (`worker.js`, `bank.js`, `zzz.js`, `store.js`, `http.js`). A pasta `dist/` é gerada pelo Vite (`npm run build`) e nunca é editada à mão.
- **Depois de mudar:** `npm run build`, depois `npm run check` (inclui `tsc --noEmit`) e `npm test`.
- **Publicar:** é uma ação externa, só com o OK do dono.
  - Desde 23/12/2026 o servidor, o banco e os arquivos ficam no notebook. Servidor e versão web saem com `servidor/instalar.sh`; os aplicativos, com `ferramentas/publicar-app.sh`. Os dois estão no ramo `nativo`, e o guia é `docs/nativo/OPERACAO.md`.
  - Se a parte web mudou, suba antes `const V = 'mv-vN'` em `public/sw.js`.
  - `npm run deploy` está desligado: poria o servidor antigo no ar, gravando no banco congelado. Também não rode `npx wrangler deploy` na raiz, que faz o mesmo sem a trava, nem migrações com `--remote`.
- **Módulo de dados novo:** entra em `src/shared/mods.ts` (fonte única usada pelo app e pelo Worker).
- **CSP estrita (`script-src 'self'`):** não use `<script>`, `<style>` nem atributos `on*=` embutidos no HTML ou nos templates; o `check.mjs` barra isso.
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
- **Mascote:** não incorpore arte de personagens de terceiros. Exceção autorizada pelo dono: imagens de agentes, motores, bangboos e materiais de Zenless Zone Zero ficam liberadas na aba ZZZ, para uso pessoal. A Eldreda (ZZZ) também é a figura da Estela por escolha do dono: a arte fica em `public/estela-arte/` (ignorada pelo git, porque o repositório é público) e é publicada só a partir deste computador.
- **Escrever a resposta (Estudos):** o dono pediu que **não** haja veredito automático; a nota é escolhida nos botões.
