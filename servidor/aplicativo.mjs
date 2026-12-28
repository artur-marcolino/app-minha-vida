// Os instaladores publicados numa pasta do notebook: o APK do Android (ferramentas/publicar-app.sh) e o MSI do Windows (ferramentas/publicar-windows.sh). Só a sessão do dono baixa.
import { createReadStream } from 'node:fs';
import { readFile, stat } from 'node:fs/promises';
import { join } from 'node:path';
import { Readable } from 'node:stream';

export function abrirAplicativo(pasta) {
  const ler = async nome => { try { return JSON.parse(await readFile(join(pasta, nome), 'utf8')); } catch (e) { if (e.code === 'ENOENT') return null; throw e; } };
  const arquivo = async (v, tipo) => {
    if (!v || !/^[a-z0-9.-]+$/i.test(v.arquivo) || !v.arquivo.endsWith(tipo)) return null;
    const c = join(pasta, v.arquivo), s = await stat(c).catch(() => null);
    return s && { corpo: Readable.toWeb(createReadStream(c)), tamanho: s.size, nome: `minha-vida-${v.nome}${tipo}` };
  };
  // novo = o app novo instalado ao lado do atual (app.minhavida.novo), com publicação só dele
  const versao = novo => ler(novo ? 'versao-novo.json' : 'versao.json'), versaoWindows = () => ler('versao-windows.json');
  return { versao, versaoWindows, apk: async novo => arquivo(await versao(novo), '.apk'), instalador: async () => arquivo(await versaoWindows(), '.msi') };
}
