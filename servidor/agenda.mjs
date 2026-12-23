// Agendador: os mesmos três horários que eram "crons" na Cloudflare (UTC).
export const TAREFAS = [
  { cron: '* * * * *', quando: () => true },                                                   // Rami: avisos e fila de trabalhos
  { cron: '17 */4 * * *', quando: d => d.getUTCMinutes() === 17 && d.getUTCHours() % 4 === 0 }, // banco
  { cron: '47 */4 * * *', quando: d => d.getUTCMinutes() === 47 && d.getUTCHours() % 4 === 0 }, // ZZZ
];

export const quais = d => TAREFAS.filter(t => t.quando(d)).map(t => t.cron);

export function agendar(rodar) {
  let timer, ultimo = Math.floor(Date.now() / 60e3), parado = false;
  const passo = () => {
    if (parado) return;
    const agora = Math.floor(Date.now() / 60e3);
    // Um minuto só roda uma vez. Depois de o notebook suspender, não refaz os minutos perdidos.
    if (agora > ultimo) {
      ultimo = agora;
      for (const c of quais(new Date(agora * 60e3))) Promise.resolve(rodar(c)).catch(e => console.error('agenda', c, e));
    }
    timer = setTimeout(passo, 60e3 - (Date.now() % 60e3) + 50);
  };
  timer = setTimeout(passo, 60e3 - (Date.now() % 60e3) + 50);
  return () => { parado = true; clearTimeout(timer); };
}
