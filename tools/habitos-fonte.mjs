// As funções de src/client/app/habitos.js que não são exportadas, prontas para rodar no Node (sem tela).
// Usado por android-habitos.mjs (ícones) e paridade-habitos-notas.mjs (contas).
import { readFileSync } from 'node:fs';
import * as base from '../src/client/app/base.js';

const ler = p => readFileSync(new URL('../src/client/app/' + p, import.meta.url), 'utf8');
export const recorte = (s, de, ate) => { const i = s.indexOf(de), f = s.indexOf(ate, i + 1); if (i < 0 || f < 0) throw new Error(`não achei «${i < 0 ? de : ate}»`); return s.slice(i, f); };

/** hoje: função que devolve AAAA-MM-DD. S: { habits }. */
export function habitosDoWeb(hoje, S = { habits: [] }) {
  const h = ler('habitos.js'), GCOL = new Function(/export const (GCOL=\[\[.*?\]\]);/.exec(ler('identidade.js'))[1].replace('GCOL=', 'return '))();
  const codigo = (recorte(h, 'const s4=', '/* ---------- hábitos: pedaços da tela') + recorte(h, 'const hCellCls=', 'function hWeek(') + recorte(h, 'function hWdays(', 'function hCard(')).replace(/^export /gm, '');
  const amb = { ...base, today: hoje, GCOL, S, daysBetween: (a, b) => Math.round((base.parse(b) - base.parse(a)) / 864e5), fdy: d => d, up1: s => s.charAt(0).toUpperCase() + s.slice(1) };
  const fora = ['HI', 'HI_CAT', 'HIK', 'HEMO', 'HTPL', 'hAuto', 'hGoal', 'hRaw', 'hVal', 'hDone', 'hStart', 'hSched', 'hDue', 'hFreqTxt', 'hStrTxt', 'hSeg', 'hScores', 'hStreak', 'hBest', 'hRate', 'hReps', 'hMissed', 'hAllDone', 'hDayStat', 'hWdays', 'hHeat', 'wkStart', 'wkCount', 'hIc'];
  const nomes = Object.keys(amb).filter(k => k !== '$' && /^[\w$]+$/.test(k));
  return new Function(...nomes, codigo + `\nreturn {${fora.join(',')}}`)(...nomes.map(k => amb[k]));
}
