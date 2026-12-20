// Minha Vida · quickparse. Parser puro de data e prioridade em linguagem natural (pt-BR) para adição rápida de tarefas.
// Sem DOM e sem imports do app para poder ser testado diretamente em Node.

const DOW = {
  domingo: 0,
  segunda: 1,
  terca: 2,
  quarta: 3,
  quinta: 4,
  sexta: 5,
  sabado: 6,
};

const pad2 = n => String(n).padStart(2, '0');
const fmtYMD = (y, m, d) => `${y}-${pad2(m)}-${pad2(d)}`;
const daysInMonth = (y, m) => new Date(Date.UTC(y, m, 0)).getUTCDate();

function parseHojeISO(hojeISO) {
  const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(hojeISO || ''));
  if (m) return [Number(m[1]), Number(m[2]), Number(m[3])];
  const now = new Date();
  return [now.getFullYear(), now.getMonth() + 1, now.getDate()];
}

function addDaysUTC(y, m, d, n) {
  const dt = new Date(Date.UTC(y, m - 1, d + n));
  return fmtYMD(dt.getUTCFullYear(), dt.getUTCMonth() + 1, dt.getUTCDate());
}

// Normaliza para minúsculas sem acentos mantendo o mapeamento de índices para a string original.
function foldWithMap(str) {
  let folded = '';
  const starts = [];
  const ends = [];
  for (let i = 0; i < str.length; i++) {
    const f = str[i].normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
    if (!f) {
      if (ends.length) ends[ends.length - 1] = i + 1;
      continue;
    }
    for (let j = 0; j < f.length; j++) {
      folded += f[j];
      starts.push(i);
      ends.push(i + 1);
    }
  }
  return { folded, starts, ends };
}

function removeSpan(str, fStart, fEnd, map) {
  const a = map.starts[fStart];
  const b = map.ends[fEnd - 1];
  return str.slice(0, a) + ' ' + str.slice(b);
}

/**
 * Extrai título, prazo (YYYY-MM-DD ou '') e prioridade (1 alta, 2 média, 3 baixa) de uma tarefa rápida em pt-BR.
 * @param {string} texto
 * @param {string} hojeISO Data de referência no formato YYYY-MM-DD.
 * @returns {{ title: string, due: string, prio: 1 | 2 | 3, hora?: string }}
 */
export function parseQuickTask(texto, hojeISO) {
  const orig = String(texto ?? '').normalize('NFC').trim();
  if (!orig) return { title: '', due: '', prio: 2 };

  const [hy, hm, hd] = parseHojeISO(hojeISO);
  const hoje = fmtYMD(hy, hm, hd);
  const hojeDow = new Date(Date.UTC(hy, hm - 1, hd)).getUTCDay();

  let cur = orig;
  let prio = 2;
  let due = '';

  // 1. Prioridade: !alta, !1, !baixa, !3 e "!!" no fim
  {
    const fm = foldWithMap(cur);
    const mBang = /(?<![\p{L}\p{N}!])!(alta|1|baixa|3)(?![\p{L}\p{N}])/u.exec(fm.folded);
    if (mBang) {
      prio = mBang[1] === 'alta' || mBang[1] === '1' ? 1 : 3;
      cur = removeSpan(cur, mBang.index, mBang.index + mBang[0].length, fm);
    } else {
      const mEnd = /(?<!!)!!\s*$/.exec(cur);
      if (mEnd) {
        prio = 1;
        cur = cur.slice(0, mEnd.index);
      }
    }
  }

  // 2. Data em linguagem natural (do padrão mais específico para o mais genérico)
  const tryMatch = (re, resolve) => {
    if (due) return;
    const fm = foldWithMap(cur);
    for (const m of fm.folded.matchAll(re)) {
      const iso = resolve(m);
      if (iso) {
        due = iso;
        cur = removeSpan(cur, m.index, m.index + m[0].length, fm);
        return;
      }
    }
  };

  // 2a. Datas numéricas DD/MM e DD/MM/AAAA
  tryMatch(
    /(?<![\p{L}\p{N}/])(?:(?:ate|no\s+dia|dia|em)\s+)?(\d{1,2})\/(\d{1,2})(?:\/(\d{4}))?(?![\p{L}\p{N}/])/gu,
    m => {
      const day = Number(m[1]);
      const month = Number(m[2]);
      if (month < 1 || month > 12 || day < 1) return '';
      // frações comuns ("1/2 kg", "3/4 xícara") não são datas quando vêm sem ano
      // (com "até"/"dia"/"em" antes é data: "pagar até 1/2" = 1º de fevereiro)
      const prep = /^(?:ate|no\s+dia|dia|em)\s/.test(m[0]);
      if (!prep && !m[3] && m[1].length === 1 && m[2].length === 1 && ['1/2', '1/3', '1/4', '2/3', '3/4'].includes(m[1] + '/' + m[2])) return '';
      if (m[3]) {
        const year = Number(m[3]);
        if (year < 1900 || year > 2999 || day > daysInMonth(year, month)) return '';
        return fmtYMD(year, month, day);
      }
      if (month === 2 && day === 29) {
        for (let y = hy; y <= hy + 8; y++) {
          if (daysInMonth(y, 2) === 29) {
            const cand = fmtYMD(y, 2, 29);
            if (cand >= hoje) return cand;
          }
        }
        return '';
      }
      if (day > daysInMonth(hy, month)) return '';
      const cand = fmtYMD(hy, month, day);
      if (cand >= hoje) return cand;
      return day <= daysInMonth(hy + 1, month) ? fmtYMD(hy + 1, month, day) : '';
    },
  );

  // 2b. "depois de amanhã" (antes de "amanhã")
  tryMatch(
    /(?<![\p{L}\p{N}])(?:ate\s+)?depois\s+de\s+amanha(?![\p{L}\p{N}])/gu,
    () => addDaysUTC(hy, hm, hd, 2),
  );

  // 2c. "amanhã"
  tryMatch(
    /(?<![\p{L}\p{N}])(?:ate\s+)?amanha(?![\p{L}\p{N}])/gu,
    () => addDaysUTC(hy, hm, hd, 1),
  );

  // 2d. "hoje"
  tryMatch(
    /(?<![\p{L}\p{N}])(?:ate\s+)?hoje(?![\p{L}\p{N}])/gu,
    () => hoje,
  );

  // 2e0. Dia da semana da semana que vem ("sexta da semana que vem", "segunda da próxima semana"):
  // a semana seguinte começa no próximo domingo
  tryMatch(
    /(?<![\p{L}\p{N}])(?:(?:na|no|ate)\s+)?(domingo|segunda(?:(?:-|\\s+)feira)?|terca(?:(?:-|\\s+)feira)?|quarta(?:(?:-|\\s+)feira)?|quinta(?:(?:-|\\s+)feira)?|sexta(?:(?:-|\\s+)feira)?|sabado)\s+(?:da|na)\s+(?:semana\s+que\s+vem|proxima\s+semana)(?![\p{L}\p{N}])/gu,
    m => {
      const target = DOW[m[1].replace(/(?:-|\s+)feira$/, '')];
      if (target == null) return '';
      return addDaysUTC(hy, hm, hd, 7 - hojeDow + target);
    },
  );

  // 2e. "semana que vem" / "próxima semana"
  tryMatch(
    /(?<![\p{L}\p{N}])(?:(?:na|ate)\s+)?(?:semana\s+que\s+vem|proxima\s+semana)(?![\p{L}\p{N}])/gu,
    () => addDaysUTC(hy, hm, hd, 7),
  );

  // 2f. "em N dias"
  tryMatch(
    /(?<![\p{L}\p{N}])em\s+(\d{1,3})\s+dias?(?![\p{L}\p{N}])/gu,
    m => addDaysUTC(hy, hm, hd, Number(m[1])),
  );

  // 2g. Dias da semana (com ou sem "-feira", com ou sem na/no/até)
  tryMatch(
    /(?<![\p{L}\p{N}])(?:(?:na|no|ate)\s+)?(domingo|segunda(?:(?:-|\s+)feira)?|terca(?:(?:-|\s+)feira)?|quarta(?:(?:-|\s+)feira)?|quinta(?:(?:-|\s+)feira)?|sexta(?:(?:-|\s+)feira)?|sabado)(?![\p{L}\p{N}])/gu,
    m => {
      const key = m[1].replace(/(?:-|\s+)feira$/, '');
      const target = DOW[key];
      if (target == null) return '';
      // sem "na/no/até" nem "-feira", só vale no começo ou no fim do texto ("dentista sexta", "sexta levar bolo"),
      // para não pegar "segunda via do boleto" ou "quinta temporada"
      const marcado = /^(?:na|no|ate)\s/.test(m[0]) || /feira$/.test(m[1]);
      if (!marcado && m.index > 0 && m.input.slice(m.index + m[0].length).trim() !== '') return '';
      const diff = (target - hojeDow + 7) % 7;
      return addDaysUTC(hy, hm, hd, diff);
    },
  );

  // 2h. "dia N" (deste mês, ou do próximo se já passou / não existir neste mês)
  tryMatch(
    /(?<![\p{L}\p{N}])(?:(?:no|ate)\s+)?dia\s+(\d{1,2})(?![\p{L}\p{N}/]|:\d)/gu,
    m => {
      const day = Number(m[1]);
      if (day < 1 || day > 31) return '';
      let y = hy;
      let mo = hm;
      if (day < hd || day > daysInMonth(y, mo)) {
        mo++;
        if (mo > 12) { mo = 1; y++; }
        while (day > daysInMonth(y, mo)) {
          mo++;
          if (mo > 12) { mo = 1; y++; }
        }
      }
      return fmtYMD(y, mo, day);
    },
  );

  const title = cur.replace(/\s+/g, ' ').trim();
  if (!title) return { title: orig, due: '', prio: 2 };
  // Tarefas têm prazo por dia. A hora é só para a prévia, sem removê-la do título.
  const hora = /(?<![\p{L}\p{N}:])(?:[01]?\d|2[0-3])(?:h(?:[0-5]\d)?|:[0-5]\d)(?![\p{L}\p{N}:])/iu.exec(title)?.[0];
  return hora ? { title, due, prio, hora } : { title, due, prio };
}
