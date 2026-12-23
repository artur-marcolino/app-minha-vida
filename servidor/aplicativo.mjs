// O APK do app Android, publicado numa pasta do notebook (veja ferramentas/publicar-app.sh). Só a sessão do dono baixa.
import { createReadStream } from 'node:fs';
import { readFile, stat } from 'node:fs/promises';
import { join } from 'node:path';
import { Readable } from 'node:stream';

export function abrirAplicativo(pasta) {
  const versao = async () => { try { return JSON.parse(await readFile(join(pasta, 'versao.json'), 'utf8')); } catch (e) { if (e.code === 'ENOENT') return null; throw e; } };
  return {
    versao,
    async apk() {
      const v = await versao();
      if (!v || !/^[a-z0-9.-]+\.apk$/i.test(v.arquivo)) return null;
      const c = join(pasta, v.arquivo), s = await stat(c).catch(() => null);
      return s && { corpo: Readable.toWeb(createReadStream(c)), tamanho: s.size, nome: `minha-vida-${v.nome}.apk` };
    },
  };
}
