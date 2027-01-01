// Controle · os ajustes que o app pode mudar. É a lista de permissão do servidor: o que não está aqui (nem em chaves.js) só muda no terminal.
//
// O "hermes config set" aceita nome errado e valor sem sentido e responde que deu certo (provado na bancada). Por isso quem confere é este arquivo:
// tipo, faixa e opções são checados antes de gravar, e a mão (servidor/controle/mao.mjs) relê depois.
//
// origem  hermes = config.yaml do Hermes · ferramenta = "hermes tools" · app = banco do app · pref = preferências do chat, que a 1.7.0 já usa
// vale    H na hora · M próxima mensagem · A próximo agente · C próxima conversa · R depois de reiniciar · ? não confirmado (docs/nativo/DADOS-CONTROLE.md tem a prova)
// tipo    op (uma opção) · lig (liga e desliga) · num (número na faixa) · lista (textos)
// perigo  recebe o valor novo e devolve [título, consequência, botão], ou nada. Com perigo, o servidor só grava se o pedido trouxer confirmado: true
import { HttpError } from '../http.js';
import { idModelo, lerModelo } from '../modelos.js';

export const PLANO_CLAUDE = 'claude-subscription-directsdk-experimental';
export const VALE = { H: 'na hora', M: 'na próxima mensagem', A: 'no próximo agente', C: 'na próxima conversa', R: 'depois de reiniciar', '?': 'sem confirmação de quando' };
export const AREAS = [['modelos', 'Modelos e raciocínio'], ['permissoes', 'Permissões e regras'], ['ferramentas', 'Ferramentas'], ['skills', 'Skills'], ['memoria', 'Memória'], ['agendadas', 'Tarefas agendadas'], ['agentes', 'Agentes ao vivo'], ['saude', 'Saúde do sistema'], ['avancado', 'Avançado']];

const op = (...l) => l.map(([v, nome, nota = '', perigo]) => ({ v, nome, nota, ...(perigo ? { perigo: true } : {}) }));
const NIVEIS = op(['low', 'Leve', 'Responde logo'], ['medium', 'Médio', 'O equilíbrio'], ['high', 'Alto', 'Pensa mais antes'], ['xhigh', 'Muito alto', 'Mais fundo ainda'], ['max', 'Máximo', 'O mais fundo. Gasta mais plano']);
const MODO = op(['smart', 'Inteligente', 'Só pede para apagar, publicar ou mexer em lançamento'], ['manual', 'Perguntar', 'Pede antes de qualquer mudança'], ['yolo', 'YOLO', 'Não pede nada', 1]);
/** Os modelos do plano (src/modelos.js) como opções. O valor é o id curto; o que vai para o Hermes é a rota. */
const modelos = (cat, ...antes) => [...op(...antes), ...cat.modelos.filter(m => m.prov === 'anthropic').map(m => ({ v: m.id, nome: m.nome.replace(/^Claude /, ''), nota: m.nota || '' }))];
const rota = (cat, id) => cat.modelos.find(m => m.id === id)?.rota || id;
const nomeModelo = v => lerModelo(idModelo(v)).nome.replace(/^Claude /, '');

const A = [];
const a = (id, area, nome, descr, x) => A.push({ id, area, nome, descr, origem: 'hermes', risco: 'baixo', chaves: x.origem && x.origem !== 'hermes' ? [] : [id], tecnico: id, ...x });
const simples = k => ({ ler: c => c(k), gravar: v => [[k, v]] });
/** Modelo de uma tarefa de apoio: automático, um modelo do plano ou o mesmo da conversa. */
const apoio = (k, nome, descr, vale = 'H') => a(`auxiliary.${k}.model`, 'modelos', nome, descr, {
  tipo: 'op', vale, padrao: '', chaves: [`auxiliary.${k}.model`, `auxiliary.${k}.provider`], opcoes: cat => modelos(cat, ['', 'automático', 'O Hermes escolhe'], ['main', 'igual ao da conversa', 'Gasta mais do plano']),
  ler: c => (c(`auxiliary.${k}.provider`) === 'main' && !c(`auxiliary.${k}.model`) ? 'main' : idModelo(c(`auxiliary.${k}.model`) || '')),
  gravar: (v, cat) => [[`auxiliary.${k}.provider`, v === '' ? null : v === 'main' ? 'main' : PLANO_CLAUDE], [`auxiliary.${k}.model`, v === '' || v === 'main' ? null : rota(cat, v)]],
});

/* ---------- modelos ---------- */
a('rami.modelo', 'modelos', 'Quem responde', 'O modelo que fala com você.', { tipo: 'op', vale: 'M', origem: 'pref', pref: ['rami', 'modelo'], padrao: 'padrao', tecnico: 'model, em cada resposta' });
a('rami.raciocinio', 'modelos', 'Quanto ela pensa', 'O tempo que a Rami gasta pensando antes de responder.', { tipo: 'op', vale: 'M', origem: 'pref', pref: ['rami', 'esforco'], padrao: 'none', tecnico: 'model_options.reasoning' });
a('agentes.modelo', 'modelos', 'Modelo dos agentes', 'Quem faz o trabalho longo.', { tipo: 'op', vale: 'A', origem: 'pref', pref: ['claude', 'modelo'], padrao: 'padrao', tecnico: 'MODELO_AGENTE' });
a('agentes.raciocinio', 'modelos', 'Raciocínio dos agentes', 'Quanto cada agente pensa.', { tipo: 'op', vale: 'A', origem: 'pref', pref: ['claude', 'esforco'], padrao: 'padrao', tecnico: 'ESFORCO_AGENTE' });
// Só faz efeito com o plugin do Claude que sabe disso (~/Documentos/plantao/voz-fluida/proposta-plugin); no oficial a chave é ignorada. 240 s: o Claude aberto ocupa uns 150 MB, e um por vez.
const A_POSTOS = `plugins.entries.${PLANO_CLAUDE}.settings.warm_next_seconds`;
a('warm_next_seconds', 'modelos', 'Claude a postos', 'Depois de cada resposta, o próximo Claude já abre e espera você falar por esse tempo. A resposta começa antes. Em 0, desligado.', { tipo: 'num', vale: 'M', min: 0, max: 240, passo: 240, unidade: ['segundo', 'segundos'], padrao: 0, risco: 'baixo: uns 150 MB do notebook enquanto espera', chaves: [A_POSTOS], tecnico: A_POSTOS,
  ler: c => Number(c(A_POSTOS)) || 0, gravar: v => [[A_POSTOS, v]] });
a('delegation.model', 'modelos', 'Modelo dos ajudantes', 'Um agente pode abrir ajudantes. Eles podem ser mais leves.', { tipo: 'op', vale: 'H', padrao: '', chaves: ['delegation.model', 'delegation.provider'],
  opcoes: cat => modelos(cat, ['', 'igual ao do agente', 'É o padrão']), ler: c => idModelo(c('delegation.model') || ''), gravar: (v, cat) => [['delegation.provider', v ? PLANO_CLAUDE : null], ['delegation.model', v ? rota(cat, v) : null]] });
a('model.default', 'modelos', 'Agendadas e terminal', 'O modelo de quando ninguém escolheu.', { tipo: 'op', vale: 'M', risco: 'médio: conta errada cobra à parte', chaves: ['model.default', 'model.provider'], padrao: 'claude-opus-5-6',
  opcoes: cat => modelos(cat), ler: c => idModelo(c('model.default') || ''), gravar: (v, cat) => [['model.provider', PLANO_CLAUDE], ['model.default', rota(cat, v)]] });
a('agent.reasoning_effort', 'modelos', 'Raciocínio das agendadas', 'O nível de quando o app não manda outro.', { tipo: 'op', vale: 'M', opcoes: () => NIVEIS, padrao: 'medium', ler: c => c('agent.reasoning_effort') || 'medium', gravar: v => [['agent.reasoning_effort', v]] });
a('app.reserva', 'modelos', 'Modelo reserva', 'O que fazer quando a cota do Claude acaba.', { tipo: 'op', vale: 'H', origem: 'app', padrao: '', risco: 'médio: código vai para a OpenAI', tecnico: 'src/reserva.js',
  opcoes: () => op(['', 'nenhum', 'Tudo para, e o app diz quando a cota volta'], ['gpt', 'GPT, só em código', 'Agente de código marcado para isso continua no GPT, com aviso. A sua conversa nunca troca sozinha: o app pergunta']) });
a('fallback_providers', 'modelos', 'Reserva do Hermes', 'Troca de modelo sozinha, em tudo.', { tipo: 'op', vale: 'M', risco: 'médio: por chave, é pago', opcoes: () => op(['', 'nenhum', 'Se o Claude falhar, a Rami para']), padrao: '',
  fixo: 'Fica desligada: ela trocaria também a sua conversa, sem perguntar. Use "Modelo reserva".', ler: c => ((c('fallback_providers') || []).length ? (c('fallback_providers')[0]?.model || 'outro') : ''), gravar: () => [] });
apoio('compression', 'Resumir conversa longa', 'Quem faz o resumo quando a conversa enche.');
apoio('title_generation', 'Dar título à conversa', 'Quem escolhe o nome.', 'C');
apoio('vision', 'Entender imagem', 'Quem olha as fotos que você manda.');
apoio('approval', 'Julgar um comando', 'No modo Inteligente, quem decide se precisa perguntar.');

/* ---------- permissões ---------- */
a('conversa.modo', 'permissoes', 'Conversa nova começa em', 'Quando a Rami e os agentes pedem o seu OK.', { tipo: 'op', vale: 'C', origem: 'app', opcoes: () => MODO, padrao: 'smart', risco: 'alto em YOLO', tecnico: 'hermes_conv.modo',
  perigo: v => v === 'yolo' && ['Toda conversa nova começa em YOLO.', 'A Rami e os agentes vão apagar, publicar e mudar o que for preciso, sem perguntar.', 'Ligar YOLO'] });
a('app.porta', 'permissoes', 'Caixa única', 'O que você escreve na tela que abre é entregue na conversa daquele assunto. A linha da caixa mostra qual foi e deixa mudar. Desligada, cada conversa que você começa ali é nova, como antes. Não muda a permissão de conversa nenhuma.', { tipo: 'lig', vale: 'H', origem: 'app', padrao: true, tecnico: 'src/porta.js' });
a('app.mesa', 'permissoes', 'Mesa', 'O app abre na Mesa: você escreve num lugar só, e o que existe de verdade aparece em peças que você move, junta e edita. Desligada, volta a tela de conversa.', { tipo: 'lig', vale: 'H', origem: 'app', padrao: true, tecnico: 'src/pecas.js' });
a('approvals.mode', 'permissoes', 'Terminal e outras entradas', 'O mesmo, para quem fala com o Hermes fora do app.', { tipo: 'op', vale: 'H', opcoes: () => MODO, padrao: 'smart', risco: 'alto em YOLO',
  ler: c => { const v = c('approvals.mode'); return v === 'off' || v === false ? 'yolo' : v; }, gravar: v => [['approvals.mode', v === 'yolo' ? 'off' : v]],
  perigo: v => v === 'yolo' && ['Fora do app, nada mais pede OK.', 'Vale para o terminal e para as agendadas, já no próximo comando.', 'Ligar YOLO'] });
export const REGRAS = [['apagar', 'Apagar arquivo ou dado'], ['publicar', 'Publicar'], ['dinheiro', 'Mexer em lançamento']];
a('regras.sempre', 'permissoes', 'Sempre pede', 'O que pede o seu OK mesmo no modo Inteligente. Além das três prontas, aceita comando com * (ex.: git commit*).', { tipo: 'lista', vale: 'H', origem: 'app', padrao: REGRAS.map(r => r[0]), prontas: REGRAS.map(([v, nome]) => ({ v, nome })), nota: 'Menos em YOLO', risco: 'alto se afrouxar', tecnico: 'plugin minha-vida-permissao',
  perigo: (v, antes) => { const saiu = REGRAS.filter(([id]) => antes.includes(id) && !v.includes(id)).map(r => r[1].toLowerCase()); return saiu.length && [`Ela deixa de pedir OK para ${saiu.join(' e ')}.`, 'Vale para a Rami e para os agentes, já na próxima ação.', 'Parar de pedir']; } });
a('command_allowlist', 'permissoes', 'Pode sem perguntar', 'Comandos já liberados para sempre.', { tipo: 'lista', vale: 'H', padrao: [], nota: 'Em qualquer modo', risco: 'alto: libera sem aviso',
  perigo: (v, antes) => { const novo = v.filter(x => !antes.includes(x)); return novo.length && ['Isto roda sem perguntar, sempre.', novo.join('\n'), 'Liberar']; } });
a('approvals.deny', 'permissoes', 'Nunca pode', 'Comandos barrados. Use * para qualquer coisa no meio.', { tipo: 'lista', vale: 'H', padrao: [], nota: 'Nem em YOLO',
  perigo: (v, antes) => { const saiu = antes.filter(x => !v.includes(x)); return saiu.length && ['Isto deixa de ser barrado.', saiu.join('\n'), 'Tirar da lista']; } });
a('approvals.cron_mode', 'permissoes', 'Agendada em ação perigosa', 'Se uma agendada pode apagar ou publicar sem você por perto.', { tipo: 'lig', vale: 'H', padrao: false, risco: 'alto se liberar', ler: c => c('approvals.cron_mode') === 'approve', gravar: v => [['approvals.cron_mode', v ? 'approve' : 'deny']],
  perigo: v => v && ['As agendadas vão agir sem você.', 'Elas poderão apagar e publicar de madrugada, sem ninguém para dizer não.', 'Liberar'] });
a('approvals.timeout', 'permissoes', 'Tempo para você responder', 'Depois disso, o pedido expira e nada é feito.', { tipo: 'num', vale: 'H', min: 1, max: 60, passo: 1, unidade: ['minuto', 'minutos'], padrao: 5, ler: c => c('approvals.timeout') / 60, gravar: v => [['approvals.timeout', v * 60]] });
a('security.redact_secrets', 'permissoes', 'Esconder senhas nas respostas', 'Tapa o que parece senha ou chave.', { tipo: 'lig', vale: 'R', padrao: true, risco: 'alto se desligar', perigo: v => !v && ['Senhas podem aparecer na conversa.', 'Só vale depois de reiniciar. Dá para voltar antes disso.', 'Desligar'] });
a('security.website_blocklist', 'permissoes', 'Sites bloqueados', 'Endereços que ela não abre.', { tipo: 'lista', vale: 'H', padrao: [], chaves: ['security.website_blocklist.domains', 'security.website_blocklist.enabled'], tecnico: 'security.website_blocklist.domains', item: /^(\*\.)?([a-z0-9-]+\.)+[a-z]{2,}$/i, itemDiz: 'Escreva só o endereço, como exemplo.com.',
  ler: c => (c('security.website_blocklist.enabled') ? c('security.website_blocklist.domains') || [] : []), gravar: v => [['security.website_blocklist.domains', v], ['security.website_blocklist.enabled', v.length > 0]] });
a('controle.rami', 'permissoes', 'A Rami muda ajuste', 'Se ela mexe aqui por conta própria ou pede antes.', { tipo: 'op', vale: 'H', origem: 'app', padrao: 'pede', risco: 'médio', tecnico: 'servidor do app', soDono: true,
  opcoes: () => op(['pede', 'pede antes', 'Você vê o antes e o depois e decide'], ['conta', 'muda e conta', 'Muda na hora, avisa e deixa Desfazer. O que é perigoso continua pedindo'], ['nunca', 'nunca', 'Só você mexe aqui']),
  perigo: v => v === 'conta' && ['Ela passa a mudar ajuste sem pedir.', 'Você fica sabendo depois, com Desfazer. O que é perigoso continua pedindo.', 'Deixar'] });

/* ---------- ferramentas ---------- */
const FER = [['web', 'Buscar na internet', 'Procura e lê páginas.'], ['browser', 'Usar o navegador', 'Abre sites, entra em contas e clica.', 'médio: entra nas suas contas'], ['terminal', 'Terminal', 'Roda comandos no computador. É a mais usada.', 'alto: sem ela quase nada anda'], ['file', 'Arquivos', 'Lê e escreve arquivos.', 'alto: sem ela quase nada anda'], ['code_execution', 'Programar em Python', 'Faz conta e gráfico com código.'], ['vision', 'Entender imagem', 'Olha fotos e telas.'], ['image_gen', 'Criar imagem', 'Desenha a partir de um pedido.'], ['skills', 'Skills', 'Lê e escreve os guias dela.'], ['todo', 'Lista de tarefas', 'Mostra os passos do trabalho.'], ['memory', 'Memória', 'Guarda o que vale para sempre.'], ['session_search', 'Buscar em conversas', 'Procura no que vocês já falaram.'], ['connections', 'Conexões', 'Usa contas e programas ligados.'], ['delegation', 'Abrir ajudantes', 'Divide o trabalho.'], ['cronjob', 'Agendar', 'Cria tarefa que roda sozinha.'], ['computer_use', 'Mexer na tela do computador', 'Move o mouse e digita por você.', 'alto: mexe no que está aberto'], ['clarify', 'Fazer pergunta com botões', 'Pergunta com opções prontas.'], ['tts', 'Falar em voz alta', 'Transforma texto em voz. O app já lê sozinho.'], ['stt', 'Ouvir áudio', 'Transcreve voz. O app já tem o ditado.'], ['video', 'Entender vídeo', 'Assiste e resume.'], ['video_gen', 'Criar vídeo', 'Gera vídeo curto. Cobra à parte.', 'médio: cobra à parte'], ['x_search', 'Buscar no X', 'Procura publicações.'], ['kanban', 'Quadro de tarefas', 'Fila com vários perfis.']];
const FER_PADRAO = new Set(['web', 'browser', 'terminal', 'file', 'code_execution', 'vision', 'image_gen', 'skills', 'todo', 'memory', 'session_search', 'connections', 'delegation', 'cronjob']);
for (const [k, nome, descr, risco = 'baixo'] of FER) a('fer.' + k, 'ferramentas', nome, descr, { tipo: 'lig', vale: 'M', origem: 'ferramenta', ferramenta: k, padrao: FER_PADRAO.has(k), risco, tecnico: 'platform_toolsets.api_server: ' + k, chaves: [],
  ...(k === 'terminal' || k === 'file' ? { perigo: v => !v && [`Sem ${k === 'file' ? 'Arquivos' : 'o Terminal'}, os agentes quase não trabalham.`, 'Já na próxima mensagem, a Rami e os agentes só vão falar e pesquisar. O que está no meio termina.', 'Desligar mesmo assim'] } : k === 'computer_use' ? { perigo: v => v && ['Ela passa a mexer na sua tela.', 'Move o mouse e digita no que estiver aberto.', 'Ligar'] } : {}) });
a('terminal.timeout', 'ferramentas', 'Tempo máximo do terminal', 'Quanto um comando pode demorar.', { tipo: 'num', vale: 'M', min: 30, max: 900, passo: 30, unidade: ['segundo', 'segundos'], padrao: 180, ...simples('terminal.timeout') });
a('terminal.backend', 'ferramentas', 'Onde o terminal roda', 'Neste computador, junto dos seus arquivos.', { tipo: 'op', vale: 'C', risco: 'médio', padrao: 'local', opcoes: () => op(['local', 'neste computador', 'Mexe nos seus arquivos']), fixo: 'A caixa isolada precisa do Docker, que não está instalado neste computador.', ...simples('terminal.backend') });
a('browser.profile', 'ferramentas', 'Navegador com o seu login', 'Usa as contas em que você já entrou.', { tipo: 'lig', vale: '?', padrao: false, risco: 'médio: acesso às suas contas', chaves: ['browser.use_real_profile'], tecnico: 'browser.use_real_profile', ...simples('browser.use_real_profile') });
a('web.backend', 'ferramentas', 'Serviço de busca', 'Quem faz a busca na internet.', { tipo: 'op', vale: 'H', padrao: '', opcoes: () => op(['', 'automático', 'O Hermes escolhe'], ['ddgs', 'gratuito', 'Sem conta. Acha menos']), ler: c => c('web.backend') || '', gravar: v => [['web.backend', v || null]] });

/* ---------- skills e memória ---------- */
a('skills.disabled', 'skills', 'Skills desligadas', 'Somem da lista dela sem apagar.', { tipo: 'lista', vale: 'C', padrao: [], ler: c => c('skills.disabled') || [] , gravar: v => [['skills.disabled', v.length ? v : null]] });
a('skills.write_approval', 'skills', 'Pedir OK para mudar skill', 'Ela propõe a mudança e você aprova.', { tipo: 'lig', vale: 'H', padrao: false });
a('curator.interval_hours', 'skills', 'Faxina de skills', 'Arquiva as que ninguém usa. Não apaga.', { tipo: 'op', vale: 'H', padrao: '7', chaves: ['curator.enabled', 'curator.interval_hours'], opcoes: () => op(['7', 'a cada 7 dias'], ['30', 'a cada 30 dias'], ['nunca', 'nunca', 'A lista só cresce']),
  ler: c => (c('curator.enabled') === false ? 'nunca' : String(Math.round(c('curator.interval_hours') / 24))), gravar: v => (v === 'nunca' ? [['curator.enabled', false]] : [['curator.enabled', true], ['curator.interval_hours', Number(v) * 24]]) });
a('memory.memory_enabled', 'memoria', 'Lembrar entre conversas', 'Se ela leva o que aprendeu para a próxima.', { tipo: 'lig', vale: 'C', padrao: true, chaves: ['memory.memory_enabled', 'memory.user_profile_enabled'], ler: c => c('memory.memory_enabled') !== false, gravar: v => [['memory.memory_enabled', v], ['memory.user_profile_enabled', v]] });
a('memory.write_approval', 'memoria', 'Pedir OK para lembrar', 'Nada entra na memória sem você ver.', { tipo: 'lig', vale: 'H', padrao: false });
a('memory.memory_char_limit', 'memoria', 'Espaço da memória', 'Quanto cabe. Maior deixa toda mensagem mais cara.', { tipo: 'op', vale: 'C', padrao: 'normal', chaves: ['memory.memory_char_limit', 'memory.user_char_limit'], opcoes: () => op(['normal', 'normal', 'Cerca de uma página'], ['grande', 'grande', 'Duas páginas. Gasta mais plano']),
  ler: c => (c('memory.memory_char_limit') > 2200 ? 'grande' : 'normal'), gravar: v => [['memory.memory_char_limit', v === 'grande' ? 4400 : 2200], ['memory.user_char_limit', v === 'grande' ? 2750 : 1375]] });
a('compression.enabled', 'memoria', 'Resumir quando encher', 'Conversa comprida perde detalhe do começo, mas não para.', { tipo: 'lig', vale: 'M', padrao: true, risco: 'médio: resumo perde detalhe' });
a('compression.threshold', 'memoria', 'Resumir a partir de', 'Quanto da conversa enche antes do resumo.', { tipo: 'num', vale: 'M', min: 20, max: 90, passo: 5, unidade: ['%', '%'], padrao: 50, ler: c => Math.round(c('compression.threshold') * 100), gravar: v => [['compression.threshold', v / 100]] });
a('app.voz_leve', 'memoria', 'Voz leve em conversa grande', 'Quando você fala por voz, ela lê só o recente e um resumo do resto, e começa a responder antes. Se você perguntar de algo antigo, ela procura primeiro. Nada some: a conversa guardada e o que você escreve continuam como estão.', { tipo: 'lig', vale: 'H', origem: 'app', padrao: false, risco: 'médio: algo antigo pode pedir uma busca', tecnico: 'servidor/fala-guardada/leve.py' });
// 62 minutos, e não 55: o Hermes guarda o agente de uma conversa por até 1 hora, com o motor que tinha ao nascer; passada a hora, quem responde já nasceu com o motor daqui.
// Um ajuste só para as duas chaves: separadas, davam para ligar a pausa com o resumo do Hermes, que perdeu detalhe no teste de 30/12/2026 (servidor/fala-guardada é o que passou).
a('compressao.pausa', 'memoria', 'Resumir quando você para', 'Encolhe a conversa parada há 1 hora. Suas mensagens e as respostas dela ficam iguais; o trabalho do meio vira notas.', { tipo: 'op', vale: 'M', padrao: 'nunca', risco: 'médio: pode perder detalhe do trabalho', chaves: ['compression.idle_compact_after_seconds', 'context.engine'], tecnico: 'compression.idle_compact_after_seconds, context.engine',
  opcoes: () => op(['nunca', 'nunca'], ['fala', 'depois de 1 hora', 'Na volta, a primeira resposta demora de 1 a 2 minutos a mais']),
  ler: c => { const p = c('compression.idle_compact_after_seconds') > 0, m = c('context.engine') === 'fala-guardada'; return p && m ? 'fala' : p || m ? 'outro' : 'nunca'; }, // só uma das duas, posta no terminal: "outro", e escolher "nunca" limpa
  perigo: v => v === 'fala' && ['Na volta de uma pausa, a primeira resposta demora mais.', 'De 1 a 2 minutos, em conversa grande, enquanto o trabalho antigo vira notas. A conversa continua inteira na tela. Dá para voltar para "nunca" quando quiser.', 'Ligar'],
  gravar: v => (v === 'fala' ? [['context.engine', 'fala-guardada'], ['compression.idle_compact_after_seconds', 3720]] : [['compression.idle_compact_after_seconds', 0], ['context.engine', 'compressor']]) });

/* ---------- agendadas e agentes ---------- */
a('cron.catch_up_missed', 'agendadas', 'Recuperar a que perdeu', 'Se o computador estava desligado, roda ao voltar.', { tipo: 'lig', vale: 'H', padrao: true });
a('cron.allow_agent_scheduling', 'agendadas', 'A Rami pode agendar sozinha', 'Uma tarefa pode criar outra.', { tipo: 'lig', vale: 'H', padrao: false, risco: 'médio' });
a('app.max_agentes', 'agentes', 'Agentes ao mesmo tempo', 'Até quantos trabalham juntos. Trabalho pesado (celular simulado, compilação, vídeo) é sempre um por vez, e ninguém começa com pouca memória livre.', { tipo: 'num', vale: 'H', origem: 'app', min: 1, max: 12, passo: 1, unidade: ['agente', 'agentes'], padrao: 3, risco: 'médio: memória do computador', tecnico: 'andarFila, em src/rami.js' });
a('app.limpeza', 'agentes', 'Limpar conversa de agente', 'A conversa de um agente sai do computador depois do fim. O título, o pedido, o resultado e os arquivos ficam. As suas conversas não entram nisto.', { tipo: 'op', vale: 'H', origem: 'app', padrao: '7', risco: 'médio: não volta', tecnico: 'servidor/limpeza.mjs',
  opcoes: () => op(['7', 'depois de 7 dias', 'Contados do fim. Se ele voltar a trabalhar, a conta recomeça'], ['nunca', 'nunca', 'As conversas dos agentes ficam inteiras']),
  perigo: v => v === '7' && ['Conversa de agente apagada não volta.', 'As que terminaram há mais de 7 dias saem aos poucos. Ficam o título, o pedido, o resultado e os arquivos.', 'Ligar a limpeza'] });
a('delegation.max_concurrent_children', 'agentes', 'Ajudantes de cada agente', 'Quantos ajudantes um agente abre de uma vez. Mais ajudantes, mais rápido e mais plano gasto.', { tipo: 'num', vale: 'H', min: 1, max: 20, passo: 1, unidade: ['ajudante', 'ajudantes'], padrao: 10, risco: 'médio: memória e plano' });
a('delegation.max_spawn_depth', 'agentes', 'Ajudante de ajudante', 'Quantos níveis podem se formar.', { tipo: 'num', vale: 'H', min: 1, max: 3, passo: 1, unidade: ['nível', 'níveis'], padrao: 1, risco: 'médio: gasta o plano rápido' });
a('agent.max_turns', 'agentes', 'Passos por resposta', 'Quantas ações cabem numa resposta.', { tipo: 'op', vale: 'M', padrao: 'sem', risco: 'médio: sem limite gasta mais plano', opcoes: () => op(['sem', 'sem limite'], ['300', '300 passos'], ['100', '100 passos', 'Para trabalho curto']),
  ler: c => { const n = Number(c('agent.max_turns')); return n > 0 && Number.isFinite(n) ? String(n) : 'sem'; }, gravar: v => [['agent.max_turns', v === 'sem' ? 'unlimited' : Number(v)]] });
a('delegation.child_timeout_seconds', 'agentes', 'Tempo do ajudante', 'Encerra o ajudante que não dá mais sinal nenhum. Quem espera o modelo ou roda um programa não conta.', { tipo: 'op', vale: '?', padrao: '0', opcoes: () => op(['0', 'sem limite'], ['3600', '1 hora'], ['1200', '20 minutos']), ler: c => String(c('delegation.child_timeout_seconds') || 0), gravar: v => [['delegation.child_timeout_seconds', Number(v)]] });
a('agent.gateway_timeout', 'agentes', 'Agente sem dar sinal', 'Depois desse tempo parado, ele é encerrado.', { tipo: 'num', vale: 'R', min: 5, max: 120, passo: 5, unidade: ['minuto', 'minutos'], padrao: 30, risco: 'médio', ler: c => Math.round(c('agent.gateway_timeout') / 60), gravar: v => [['agent.gateway_timeout', v * 60]] });

/* ---------- saúde e avançado ---------- */
a('copia.fora', 'saude', 'Cópia fora do computador', 'A cópia do Hermes tem as senhas das suas contas.', { tipo: 'op', vale: 'H', origem: 'app', padrao: 'aqui', risco: 'alto: tem senhas', opcoes: () => op(['aqui', 'fica só aqui', 'Se o notebook quebrar, os ajustes se perdem']), fixo: 'Decidido em 26/12/2026: por enquanto, só no notebook.', tecnico: 'servidor/fora.sh' });
a('logging.level', 'saude', 'Detalhe dos registros', 'Quanto ele anota do que acontece por dentro.', { tipo: 'op', vale: 'R', padrao: 'INFO', risco: 'médio: pode ter dado pessoal', opcoes: () => op(['INFO', 'normal'], ['DEBUG', 'detalhado', 'Ajuda a achar defeito. Ocupa mais']) });
a('checkpoints.enabled', 'saude', 'Desfazer mudança em arquivo', 'Guarda um retrato antes de ela mexer.', { tipo: 'lig', vale: 'M', padrao: false, risco: 'baixo: ocupa até 500 MB' });
a('sessions.auto_prune', 'saude', 'Faxina de conversas', 'Apaga as antigas sozinho.', { tipo: 'op', vale: 'H', padrao: 'nunca', risco: 'alto: não volta', chaves: ['sessions.auto_prune', 'sessions.retention_days'], opcoes: () => op(['nunca', 'nunca'], ['365', 'depois de 1 ano', 'Não tem volta', 1], ['90', 'depois de 90 dias', 'Não tem volta', 1]),
  ler: c => (c('sessions.auto_prune') ? String(c('sessions.retention_days')) : 'nunca'), gravar: v => (v === 'nunca' ? [['sessions.auto_prune', false]] : [['sessions.retention_days', Number(v)], ['sessions.auto_prune', true]]),
  perigo: v => v !== 'nunca' && ['Conversa apagada não volta.', `As conversas sem uso há mais de ${v === '365' ? '1 ano' : v + ' dias'} somem do computador em até 1 hora. Desligar depois não traz de volta.`, 'Ligar a faxina'] });
a('agent.service_tier', 'avancado', 'Fila rápida paga', 'Passa na frente, quando o provedor tem.', { tipo: 'lig', vale: 'M', padrao: false, risco: 'médio: cobra à parte', fixo: 'Não faz efeito no plano que você usa: o Hermes só passa na frente com chave paga direto da Anthropic ou da OpenAI.', ler: c => !['', 'normal', null, undefined].includes(c('agent.service_tier')), gravar: v => [['agent.service_tier', v ? 'fast' : '']] });
a('tool_loop_guardrails.enabled', 'avancado', 'Freio de repetição', 'Avisa quando ela insiste no mesmo erro.', { tipo: 'lig', vale: 'M', padrao: true, chaves: ['tool_loop_guardrails.warnings_enabled'], tecnico: 'tool_loop_guardrails.warnings_enabled', ...simples('tool_loop_guardrails.warnings_enabled') });
a('memory.provider', 'avancado', 'Memória em outro serviço', 'Seus dados saem do computador.', { tipo: 'op', vale: 'C', padrao: '', risco: 'alto: dados saem do computador', opcoes: () => op(['', 'nenhum']), fixo: 'Pede conta num serviço de fora: só pelo terminal, com hermes memory setup.', ler: c => c('memory.provider') || '', gravar: () => [] });
a('hooks', 'avancado', 'Ganchos', 'Comando que roda sozinho quando algo acontece.', { tipo: 'lista', vale: 'R', padrao: [], risco: 'alto: roda sem perguntar', fixo: 'Gancho roda comando sem perguntar: só se escreve no terminal.', ler: c => Object.keys(c('hooks') || {}), gravar: () => [] });
a('webhooks', 'avancado', 'Avisos de fora', 'Um site chama a Rami.', { tipo: 'lig', vale: 'R', padrao: false, risco: 'alto: abre outra porta', chaves: ['platforms.webhook.enabled'], tecnico: 'hermes webhook', fixo: 'Abre uma porta para a internet: só pelo terminal, com hermes webhook.', ler: c => c('platforms.webhook.enabled') === true, gravar: () => [] });

for (const x of A) if (x.origem === 'hermes' && !x.ler) Object.assign(x, simples(x.id));
export const AJUSTES = new Map(A.map(x => [x.id, x]));
/** Toda chave do Hermes que um ajuste lê: é o que a mão devolve sempre. */
export const CHAVES_DOS_AJUSTES = [...new Set(A.flatMap(x => x.chaves))];
export const DO_AJUSTE = new Map(A.flatMap(x => x.chaves.map(k => [k, x.id])));

export const opcoes = (x, cat) => x.opcoes?.(cat) || null;
/** O valor em palavras, para a linha, o histórico e o pedido da Rami. */
export function emPalavras(x, v, cat) {
  if (v == null) return 'sem valor';
  if (x.tipo === 'lig') return v ? 'ligado' : 'desligado';
  if (x.tipo === 'num') return !x.unidade ? String(v) : x.unidade[0] === '%' ? v + '%' : `${v} ${v === 1 ? x.unidade[0] : x.unidade[1]}`;
  if (x.tipo === 'lista') return Array.isArray(v) && v.length ? v.map(i => x.prontas?.find(p => p.v === i)?.nome || i).join(', ') : 'nenhum';
  return opcoes(x, cat)?.find(o => o.v === v)?.nome || (/^(claude|gpt)-/.test(v) ? nomeModelo(v) : String(v) || 'nenhum');
}

const ruim = (m, codigo = 'valor_invalido') => { throw new HttpError(400, codigo, m); };
/** Confere tipo, faixa e opção. Devolve o valor limpo; o que não serve vira erro com o motivo em português. */
export function conferir(x, v, cat) {
  if (x.tipo === 'lig') return typeof v === 'boolean' ? v : ruim(`${x.nome}: use ligado ou desligado.`);
  if (x.tipo === 'num') {
    if (typeof v !== 'number' || !Number.isFinite(v)) ruim(`${x.nome}: precisa ser um número.`);
    if (v < x.min || v > x.max) ruim(`${x.nome}: vai de ${x.min} a ${x.max}.`);
    if (Math.abs((v - x.min) / x.passo - Math.round((v - x.min) / x.passo)) > 1e-9) ruim(`${x.nome}: vai de ${x.passo} em ${x.passo}.`);
    return v;
  }
  if (x.tipo === 'lista') {
    if (!Array.isArray(v) || v.length > 100) ruim(`${x.nome}: precisa ser uma lista de até 100 itens.`);
    const l = [...new Set(v.map(i => (typeof i === 'string' ? i.trim() : ruim(`${x.nome}: cada item é um texto.`))))];
    for (const i of l) {
      if (!i || i.length > 300 || /[\u0000-\u001f]/.test(i)) ruim(`${x.nome}: item vazio, longo demais ou com quebra de linha.`);
      if (/^[*?\s]+$/.test(i)) ruim(`${x.nome}: "${i}" vale para tudo. Escreva o comando.`);
      if (x.item && !x.item.test(i)) ruim(`${x.nome}: "${i}" não serve. ${x.itemDiz}`);
    }
    return l;
  }
  const l = opcoes(x, cat);
  if (typeof v !== 'string' || !l?.some(o => o.v === v)) ruim(`${x.nome}: escolha uma das opções.`);
  return v;
}
export const igual = (a, b) => JSON.stringify(a) === JSON.stringify(b);
