// A chave entre o servidor do app e a mão. Sai de um segredo que só está em ambiente.env, sem guardar segredo novo.
import { createHash } from 'node:crypto';

/** Recebe o texto do ambiente.env ou o objeto já lido. */
export function chaveDaMao(ambiente) {
  const de = typeof ambiente === 'string' ? n => ambiente.match(new RegExp(`^\\s*${n}\\s*=\\s*"?([^"\\n]*?)"?\\s*$`, 'm'))?.[1] : n => ambiente[n];
  const base = de('TOKEN_ENC_KEY') || de('HERMES_KEY');
  if (!base) throw new Error('falta TOKEN_ENC_KEY no ambiente');
  return createHash('sha256').update('mao-do-controle:' + base).digest('hex');
}
