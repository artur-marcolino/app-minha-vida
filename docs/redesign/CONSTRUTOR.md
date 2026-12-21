# Briefing do construtor (KŌBŌ 98)

Você é um construtor do redesign KŌBŌ 98 do app Minha Vida (PWA em Vite; o cliente fica em `src/client`).
Você recebe **uma tarefa** (uma área do app). Faça só ela, na sua worktree, e termine com um commit.
Escreva tudo em português do Brasil: textos da interface, comentários e a mensagem do commit.

## Leia antes de mexer
1. `docs/redesign/REDESIGN.md` (regras do redesign) e `docs/redesign/DESIGN.md` (tokens e tempos).
2. As pranchas da sua tarefa em `docs/redesign/telas/<Tela>.html` (o HTML é a referência de estrutura e classes)
   e as fotos delas em `C:/Users/noeli/AppData/Local/hermes/cache/scratch/k98/refs/<Tela>.png` (PC 1440 × 900, celular 390 × 844).
   Veja as fotos com a ferramenta de visão.
3. `src/client/styles/k98/base.css`: os componentes prontos (vindos de `docs/redesign/k98.css`). **Use essas classes**; não copie o CSS das pranchas.
   Diferenças em relação às pranchas: a raiz é `.k98` (no `body`), `.num` virou `.knum`, e não existem `.tg`, `.ov`, `.scrim`, `.pc`, `.mob`, `.pctop`
   (eram interruptores de protótipo e a moldura da prancha). O olho de Finanças é `.k-olho` num contêiner com `.money` dentro.
4. O código atual da sua área (arquivos listados na tarefa). Entenda o que cada botão faz antes de trocar o HTML.

## O que já existe (não mexa)
- **Casca** (`app/k98-casca.js`, `styles/k98/casca.css`): ícones à esquerda, doca da Rami à direita e barra de tarefas no PC;
  barra de título, faixa da Rami, abas e botão + no celular. Sua área só desenha o conteúdo que vai dentro de `#main`.
- `#main` é uma coluna flex (`gap` 16 px no PC, 14 px no celular) que rola sozinha. Ponha suas janelas `.win` direto nele.
  No PC a área útil tem cerca de 860 px de largura (com a doca) ou 1270 px (Hoje e Rami, sem doca); no celular, 361 px.
- O app troca para o layout de celular em **≤ 760 px** (use `@media (max-width: 760px)`). O mesmo HTML serve aos dois: reorganize com CSS.
- As entradas animadas (`.win`, `.row`, `.fill`, `.cd`, `.stat`, `.vb i`, `.heat`, `.count`, `.type`) só tocam quando se troca de área
  (o `#main` ganha `.k-entra`). O app redesenha `#main` a cada mudança de dado, então não crie animação que dispare a cada desenho.
  Se precisar de uma animação de troca de estado (ex.: virar o card), use uma classe sua e ponha a regra no seu CSS.
- `prefers-reduced-motion` já desliga tudo em `base.css`. Movimento sempre em degraus (`steps()`), nunca curvas suaves.
- Ajudantes prontos:
  - `px(nome, tamanho)` em `app/k98-icones.js`: ícone em pixel 16 × 16. Nomes: `home cal check note coin bars cards pad search plus menu x left eye sync pin trash voice bolt tune disk import exit fire dots star lock` (são todos; não há ícone de enviar nem de anexo: use `px('left',16,'px-dir')` para enviar e `plus` para anexar). Para seta à direita use `px('left',16,'px-dir')`; para baixo, `px('left',16,'px-baixo')`.
  - `ic(nome)` (de `identidade.js`) já devolve o ícone em pixel quando há equivalente.
  - `rami(expressao, largura, classes)` em `app/k98-rami.js`: o bichinho da Rami (`neutra feliz pensando dormindo comemorando confusa`). Larguras múltiplas de 32 ficam nítidas. Classe `bob` faz flutuar; `think` pisca a auréola.
  - `ramiAsc(escala, classes)` em `app/k98-asc.js`: o retrato em texto (`.asc`), lido de `src/client/k98/rami_100.txt`. Não embuta o desenho nem mude o font-size: o tamanho vem da escala.
  - `ramiFala(rota)` em `app/k98-casca.js`: uma frase curta da Rami com os dados reais da área.

## Lições do piloto (Hoje)
- Mantenha a classe `wrap` no elemento raiz que sua área devolve (`<div class="wrap ...">`): `api.js` e `movimento.js` procuram `#main > .wrap`.
  A casca já tira dele a largura máxima e o respiro do visual antigo e o deixa como coluna flex com o mesmo espaçamento do `#main`.
- No celular a faixa da Rami (embaixo, `.mrami`) já mostra a fala dela sobre a área: não repita essa fala dentro do conteúdo no celular.
- Os componentes antigos que você mantiver (chips, botões `hm-*`, `tb-btn`...) ainda carregam cor e fundo do visual antigo: sobrescreva no seu CSS
  ou troque a classe pela do KŌBŌ 98 (`.btn`, `.chip`, `.tag`).
- O visual antigo pinta textos de claro; dentro de `.win` e `.sheet` o texto já herda a cor escura da janela.

## Regras (valem sempre)
1. **Só a camada visual.** Mude o HTML gerado e o CSS. Não mude regras de negócio, dados, gravação, rotas da API, o Worker (`src/*.js` fora de `src/client`), `api.js`, `main.js` nem `eventos.js`.
2. **Só os arquivos permitidos na sua tarefa.** Se precisar de algo fora deles, não mexa: anote no relatório final.
3. **Não quebre comportamento.** Os botões funcionam por `data-act="..."`, `data-id`, `id` e classes que outros arquivos procuram
   (`eventos.js`, `gestos.js`, `dialogos.js`, `comandos.js`). Antes de remover ou renomear qualquer `data-act`, `id` ou classe, procure com `grep -rn` em `src/client`.
   Na dúvida, mantenha o atributo no elemento novo. Toda função da área continua disponível (nada some, só muda de cara).
4. **Dados reais.** Os números e nomes das pranchas são de exemplo. Use o que o app já calcula.
5. **A assistente se chama Rami.** Nunca escreva "Estela" na interface.
6. **CSP estrita:** nada de `<style>`, `<script>` nem `on*=` no HTML ou nos templates (o `tools/check.mjs` barra). Atributo `style="--x:..."` pode.
7. **Sem emoji** na interface. Ícones só com `px()`/`rami()`.
8. **Sem internet:** nada de URLs externas (fontes já são locais).
9. **CSS:** escreva só no seu arquivo `src/client/styles/k98/<area>.css`. Ele fica fora de camada e ganha do visual antigo (que está em `@layer legado`), então não precisa de `!important`.
   Prefixe seletores novos com a classe-raiz da sua área para não vazar para outras telas.
10. Não use PowerShell `Set-Content`/`Out-File` (estragam acentos). Use as ferramentas de arquivo.
11. Não rode `npm run deploy`, `wrangler` nem nada que publique ou toque na conta. Não mexa em `.dev.vars`, `secrets/`, `config.env`.
12. Não instale pacotes.

## Como conferir
```
npm run build
K98_PORTA=<porta> K98_CDP=<cdp> node tools/dev/k98/fotos.mjs <prefixo> 390,1440 <rotas>
```
O servidor da porta e o Edge do CDP **já estão rodando** para você (veja a tarefa); não abra outros nem feche esses.
As fotos saem em `tools/dev/shots/<prefixo>-<largura>-<rota>.jpg`. Olhe as fotos com a ferramenta de visão e compare com as pranchas.
As medidas no fim mostram rolagem lateral, textos cortados e erros do console: deixe sem rolagem lateral e sem erros.
Para inspecionar algo: `K98_PORTA=<porta> K98_CDP=<cdp> node tools/dev/k98/olhar.mjs 390 <rota> "<expressão JS>"`.
Depois: `npm run check` e `npm test` têm de passar.

## Ao terminar
1. `git add` só dos arquivos que você mudou e `git commit -m "KŌBŌ 98: <área> ..."` (em português).
2. Responda com: arquivos alterados; o que ficou igual à prancha; o que ficou diferente e por quê; o que você não conseguiu fazer.
