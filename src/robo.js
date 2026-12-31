// Minha Vida · como nasce o robô de um agente: a cabeça sai do pedido e a cor é a primeira que nenhum vivo usa. Fica gravado e não muda mais.
// As regras são as do elenco aprovado (tools/robos/elenco.js, função nasce); tools/test/robo.test.mjs compara as duas. O desenho mora no aplicativo.
export const CORES = ['anil', 'mostarda', 'coral', 'ceu', 'ameixa', 'lilas', 'ardosia', 'cacau'];
export const PISTAS = [
  ['carteiro', /^progresso|e-?mail|mandar|reserv|login|conta\b|cadastr|banco|comprar|agendar|recado|mensagem/i],
  ['ponteiro', /test|confer|valid|revis|audit|medi[rç]|prova\b|ensai/i],
  ['chave', /consert|corrig|bug|erro|c[oó]digo|program|servidor|instala(dor|r o)|app\b|api\b|site novo|publicar|implement/i],
  ['lapis', /imagem|desenh|arte|maquete|visual|[ií]cone|capa|tela|v[ií]deo|anima/i],
  ['luneta', /pesquis|procur|busc|ach(ar|a)\b|barat|hotel|compar|vaga|radar|levantar|refer[eê]ncia|\bler\b/i],
  ['barras', /planilha|gasto|extrato|dinheiro|finan|soma|tabela|dados|estat|calcul|or[cç]amento/i],
  ['datilo', /resum|escrev|texto|relat[oó]rio|plano|nota|roteiro|proposta|documento|aula/i],
];
export const oficioDe = (titulo = '', pedido = '') => { for (const s of [titulo, pedido]) for (const [k, re] of PISTAS) if (re.test(s)) return k; return 'chaleira'; };
const hash = s => { let h = 2166136261; for (const c of String(s)) { h ^= c.charCodeAt(0); h = Math.imul(h, 16777619); } return h >>> 0; };
/** O robô de quem nasceu antes de existir a coluna: sempre o mesmo, tirado do id. */
export const corDoId = id => CORES[hash(id) % CORES.length];
export const corNova = (id, usadas = []) => CORES.find(c => !usadas.includes(c)) || corDoId(id);
/** O robô de uma linha de hermes_trabalhos. */
export const roboDe = t => ({ cor: t.cor || corDoId(t.conv_id), oficio: t.oficio || oficioDe(t.titulo, t.pedido) });
