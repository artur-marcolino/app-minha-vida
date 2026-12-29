// Minha Vida · lista única dos módulos de dados (compartilhada entre navegador e Worker).
// Qualquer módulo novo entra aqui uma vez só: o app e o servidor passam a aceitar juntos.

export const CORE_MODS = ['notes', 'events', 'tasks', 'tx', 'bills', 'habits'] as const;
export const CLIENT_MODS = [...CORE_MODS, 'decks', 'cards', 'revlog', 'hist', 'zzz'] as const;
// Só o app novo conhece estes: a 1.7.0 e a web não os abrem nem os regravam (docs/nativo/DADOS-NOVOS.md).
export const NOVOS_MODS = ['fixos', 'vr', 'lembretes', 'propostas', 'ajustes'] as const;
export const ALL_MODS = [...CLIENT_MODS, 'bank', 'prefs', ...NOVOS_MODS] as const;
// Módulos que crescem sem limite e moram em tabelas próprias no D1 (linha por item).
export const SPLIT_MODS = ['tx', 'cards', 'hist'] as const;

export type CoreMod = (typeof CORE_MODS)[number];
export type ClientMod = (typeof CLIENT_MODS)[number];
export type ServerMod = (typeof ALL_MODS)[number];
export type SplitMod = (typeof SPLIT_MODS)[number];

export const SERVER_MODS: ReadonlySet<string> = new Set<string>(ALL_MODS);
export const SPLIT_MOD_SET: ReadonlySet<string> = new Set<string>(SPLIT_MODS);
