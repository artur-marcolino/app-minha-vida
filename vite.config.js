// Build do app (navegador): src/client → dist/, que o Worker serve como assets (wrangler.jsonc).
// public/ (ícones, imagens do ZZZ, manifesto, service worker, _headers) é copiado como está.
// JS e CSS saem em arquivos com hash no nome (cache longo, e nenhum script embutido: CSP sem 'unsafe-inline').
import { defineConfig } from 'vite';
import { readFileSync, writeFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { fileURLToPath } from 'node:url';

const dist = fileURLToPath(new URL('./dist/', import.meta.url));

// O service worker guarda o app para abrir sem internet: recebe a lista dos arquivos do build
// e uma versão que muda sozinha quando eles mudam.
function swAssets() {
  let files = [];
  return {
    name: 'mv-sw-assets',
    apply: 'build',
    generateBundle(_, bundle) { files = Object.keys(bundle).filter(f => f.startsWith('assets/')).map(f => '/' + f).sort(); },
    closeBundle() {
      const p = dist + 'sw.js';
      let s = readFileSync(p, 'utf8');
      const h = createHash('sha256').update(files.join('\n')).digest('hex').slice(0, 8);
      const n1 = s.length;
      s = s.replace("const ASSETS = [];", () => `const ASSETS = ${JSON.stringify(files)};`)
        .replace(/const V = '([^']+)';/, (_, v) => `const V = '${v}-${h}';`);
      if (s.length === n1) throw new Error('sw.js: não achei "const ASSETS = [];" para preencher');
      writeFileSync(p, s);
    },
  };
}

// KŌBŌ 98: o visual antigo (styles/legado) entra numa camada de cascata própria e sem !important.
// Assim qualquer regra do visual novo (styles/k98, fora de camada) ganha dele sem briga de especificidade,
// e o legado só segura o que ninguém redesenhou ainda (estrutura, estados escondidos, folhas).
// @font-face e @property ficam fora da camada (não precisam dela e alguns navegadores recusam @property dentro).
function legado() {
  return {
    name: 'k98-legado',
    enforce: 'pre',
    transform(code, id) {
      const f = id.split('?')[0].replace(/\\/g, '/');
      if (!/\/styles\/legado\/[^/]+\.css$/.test(f)) return null;
      const fora = [];
      const resto = code
        .replace(/@property\s+[^{]+\{[^}]*\}/g, m => { fora.push(m); return ''; })
        .replace(/@font-face\s*\{[^}]*\}/g, m => { fora.push(m); return ''; })
        .replace(/\s*!important/g, '');
      return { code: `${fora.join('\n')}\n@layer legado{\n${resto}\n}\n`, map: null };
    },
  };
}

export default defineConfig({
  root: 'src/client',
  publicDir: '../../public',
  build: {
    outDir: '../../dist',
    emptyOutDir: true,
    target: 'es2022',
    assetsInlineLimit: 0,
    modulePreload: { polyfill: false },
    rollupOptions: { input: { main: fileURLToPath(new URL('./src/client/index.html', import.meta.url)), local: fileURLToPath(new URL('./src/client/local.html', import.meta.url)) } },
  },
  plugins: [legado(), swAssets()],
});
