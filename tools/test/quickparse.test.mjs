// Testes do parser de tarefas rápidas em linguagem natural (src/client/app/quickparse.js). Roda com: npm test
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { parseQuickTask } from '../../src/client/app/quickparse.js';

const HOJE = '2026-12-12'; // sábado

test('hora na prévia não altera o título, prazo ou prioridade', () => {
  assert.deepEqual(parseQuickTask('Bom dia 10:30', HOJE), {
    title: 'Bom dia 10:30', due: '', prio: 2, hora: '10:30',
  });
  for (const hora of ['10h', '9h05', '09:30', '00:00', '23H59']) {
    assert.deepEqual(parseQuickTask(`Pagar boleto amanhã às ${hora} !alta`, HOJE), {
      title: `Pagar boleto às ${hora}`, due: '2026-12-13', prio: 1, hora,
    });
  }
  for (const texto of ['Estudar 25h', 'Ler 10:65', 'SKU10h', 'Ver 10h30min', 'Ver 1:20:30']) {
    assert.deepEqual(parseQuickTask(texto, HOJE), { title: texto, due: '', prio: 2 });
  }
});

test('critérios de aceite principais', () => {
  assert.deepEqual(parseQuickTask('dentista sexta', HOJE), { title: 'dentista', due: '2026-12-18', prio: 2 });
  assert.deepEqual(parseQuickTask('pagar luz amanhã !alta', HOJE), { title: 'pagar luz', due: '2026-12-13', prio: 1 });
  assert.deepEqual(parseQuickTask('ligar dia 5', HOJE), { title: 'ligar', due: '2027-01-05', prio: 2 });
  assert.deepEqual(parseQuickTask('comprar pão', HOJE), { title: 'comprar pão', due: '', prio: 2 });
});

test('hoje, amanhã sem acento e depois de amanhã', () => {
  assert.deepEqual(parseQuickTask('revisar contrato hoje', HOJE), { title: 'revisar contrato', due: '2026-12-12', prio: 2 });
  assert.deepEqual(parseQuickTask('levar carro amanha', HOJE), { title: 'levar carro', due: '2026-12-13', prio: 2 });
  assert.deepEqual(parseQuickTask('entregar relatório depois de amanhã', HOJE), { title: 'entregar relatório', due: '2026-12-14', prio: 2 });
  assert.deepEqual(parseQuickTask('enviar fotos depois de amanha', HOJE), { title: 'enviar fotos', due: '2026-12-14', prio: 2 });
});

test('dias da semana: se for hoje usa hoje', () => {
  assert.deepEqual(parseQuickTask('ir à feira sábado', HOJE), { title: 'ir à feira', due: '2026-12-12', prio: 2 });
  assert.deepEqual(parseQuickTask('mercado no sabado', HOJE), { title: 'mercado', due: '2026-12-12', prio: 2 });
});

test('dias da semana: domingo a sexta com e sem -feira e preposições', () => {
  assert.deepEqual(parseQuickTask('almoço domingo', HOJE), { title: 'almoço', due: '2026-12-13', prio: 2 });
  assert.deepEqual(parseQuickTask('reunião na segunda-feira', HOJE), { title: 'reunião', due: '2026-12-14', prio: 2 });
  assert.deepEqual(parseQuickTask('estudar na terça', HOJE), { title: 'estudar', due: '2026-12-15', prio: 2 });
  assert.deepEqual(parseQuickTask('enviar proposta até quarta-feira', HOJE), { title: 'enviar proposta', due: '2026-12-16', prio: 2 });
  assert.deepEqual(parseQuickTask('academia ate quinta', HOJE), { title: 'academia', due: '2026-12-17', prio: 2 });
  assert.deepEqual(parseQuickTask('fechar mês na sexta-feira', HOJE), { title: 'fechar mês', due: '2026-12-18', prio: 2 });
});

test('semana que vem e próxima semana somam 7 dias', () => {
  assert.deepEqual(parseQuickTask('agendar revisão semana que vem', HOJE), { title: 'agendar revisão', due: '2026-12-19', prio: 2 });
  assert.deepEqual(parseQuickTask('marcar médico próxima semana', HOJE), { title: 'marcar médico', due: '2026-12-19', prio: 2 });
  assert.deepEqual(parseQuickTask('falar com contador na proxima semana', HOJE), { title: 'falar com contador', due: '2026-12-19', prio: 2 });
});

test('dia N neste mês, hoje e virada de mês/ano', () => {
  assert.deepEqual(parseQuickTask('pagar condomínio dia 15', HOJE), { title: 'pagar condomínio', due: '2026-12-15', prio: 2 });
  assert.deepEqual(parseQuickTask('pagar fatura dia 12', HOJE), { title: 'pagar fatura', due: '2026-12-12', prio: 2 });
  assert.deepEqual(parseQuickTask('renovar seguro até dia 31', HOJE), { title: 'renovar seguro', due: '2026-12-31', prio: 2 });
  assert.deepEqual(parseQuickTask('pagar boleto dia 30', '2026-02-10'), { title: 'pagar boleto', due: '2026-03-30', prio: 2 });
});

test('datas DD/MM e DD/MM/AAAA', () => {
  assert.deepEqual(parseQuickTask('viagem 25/12', HOJE), { title: 'viagem', due: '2026-12-25', prio: 2 });
  assert.deepEqual(parseQuickTask('matrícula 10/01', HOJE), { title: 'matrícula', due: '2027-01-10', prio: 2 });
  assert.deepEqual(parseQuickTask('renovar passaporte 15/12/2027', HOJE), { title: 'renovar passaporte', due: '2027-12-15', prio: 2 });
  assert.deepEqual(parseQuickTask('conferir 31/02', HOJE), { title: 'conferir 31/02', due: '', prio: 2 });
});

test('em N dias', () => {
  assert.deepEqual(parseQuickTask('trocar filtro em 3 dias', HOJE), { title: 'trocar filtro', due: '2026-12-15', prio: 2 });
  assert.deepEqual(parseQuickTask('responder e-mail em 1 dia', HOJE), { title: 'responder e-mail', due: '2026-12-13', prio: 2 });
});

test('prioridades !alta, !1, !baixa, !3 e !! no fim', () => {
  assert.deepEqual(parseQuickTask('backup servidor !1', HOJE), { title: 'backup servidor', due: '', prio: 1 });
  assert.deepEqual(parseQuickTask('organizar gaveta !baixa', HOJE), { title: 'organizar gaveta', due: '', prio: 3 });
  assert.deepEqual(parseQuickTask('ver vídeo !3 sexta', HOJE), { title: 'ver vídeo', due: '2026-12-18', prio: 3 });
  assert.deepEqual(parseQuickTask('pagar aluguel !!', HOJE), { title: 'pagar aluguel', due: '', prio: 1 });
  assert.deepEqual(parseQuickTask('enviar documento amanhã!!', HOJE), { title: 'enviar documento', due: '2026-12-13', prio: 1 });
});

test('não confunde palavras dentro de outras (limites de palavra)', () => {
  assert.deepEqual(parseQuickTask('hojerizar notas', HOJE), { title: 'hojerizar notas', due: '', prio: 2 });
  assert.deepEqual(parseQuickTask('comprar sextante antigo', HOJE), { title: 'comprar sextante antigo', due: '', prio: 2 });
  assert.deepEqual(parseQuickTask('tocar terceto no violão', HOJE), { title: 'tocar terceto no violão', due: '', prio: 2 });
  assert.deepEqual(parseQuickTask('ler sobre amanhãzinho', HOJE), { title: 'ler sobre amanhãzinho', due: '', prio: 2 });
});

test('maiúsculas, acentos preservados e espaços duplos removidos', () => {
  assert.deepEqual(
    parseQuickTask('  Reunião   com   João   NA TERÇA-FEIRA  !ALTA  ', HOJE),
    { title: 'Reunião com João', due: '2026-12-15', prio: 1 },
  );
});

test('título vazio após remoção volta ao texto original com due vazio', () => {
  assert.deepEqual(parseQuickTask('amanhã', HOJE), { title: 'amanhã', due: '', prio: 2 });
  assert.deepEqual(parseQuickTask('sexta !alta', HOJE), { title: 'sexta !alta', due: '', prio: 2 });
  assert.deepEqual(parseQuickTask('   ', HOJE), { title: '', due: '', prio: 2 });
});

test('data no início ou no meio da frase também é removida corretamente', () => {
  assert.deepEqual(parseQuickTask('sexta levar bolo para o escritório', HOJE), { title: 'levar bolo para o escritório', due: '2026-12-18', prio: 2 });
  assert.deepEqual(parseQuickTask('enviar até 20/12 relatório anual', HOJE), { title: 'enviar relatório anual', due: '2026-12-20', prio: 2 });
});

test('prioridade !alta não casa com palavras mais longas nem dígitos extras', () => {
  assert.deepEqual(parseQuickTask('testar !altar e !10', HOJE), { title: 'testar !altar e !10', due: '', prio: 2 });
});

test('dia inválido é ignorado sem quebrar o título', () => {
  assert.deepEqual(parseQuickTask('reunião dia 0 e dia 35', HOJE), { title: 'reunião dia 0 e dia 35', due: '', prio: 2 });
});

test('frações não viram data; datas curtas continuam valendo', () => {
  assert.deepEqual(parseQuickTask('comprar 1/2 kg de café', HOJE), { title: 'comprar 1/2 kg de café', due: '', prio: 2 });
  assert.equal(parseQuickTask('reunião 5/1', HOJE).due, '2027-01-05');
  assert.equal(parseQuickTask('Dentista SEXTA-FEIRA', HOJE).due, '2026-12-18');
  assert.equal(parseQuickTask('ir ao sextante', HOJE).due, '');
});

test('casos da revisão: segunda via, dia inválido, até 1/2, semana que vem', () => {
  assert.deepEqual(parseQuickTask('Solicitar segunda via do boleto', HOJE), { title: 'Solicitar segunda via do boleto', due: '', prio: 2 });
  assert.deepEqual(parseQuickTask('ver quinta temporada', HOJE), { title: 'ver quinta temporada', due: '', prio: 2 });
  assert.equal(parseQuickTask('ligar na sexta para o João', HOJE).due, '2026-12-18');
  assert.equal(parseQuickTask('Pagar dia 31/02', HOJE).due, '');
  assert.equal(parseQuickTask('Pagar até 1/2', HOJE).due, '2027-02-01');
  assert.deepEqual(parseQuickTask('Dentista sexta da semana que vem', '2026-12-15'), { title: 'Dentista', due: '2026-12-25', prio: 2 });
});
