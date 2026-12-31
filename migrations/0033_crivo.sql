-- O crivo da Rami: nenhuma ideia da oficina é preparada, e nenhum resultado chega a ele, sem a decisão escrita dela. Decisão do Artur, 30/12/2026.
-- Só acrescenta tabelas e gatilhos nas tabelas da oficina (0032), que nasceram vazias: nada do app muda, e a versão anterior do servidor funciona com este banco.
-- As travas ficam aqui, e não só no programa, para valer seja quem for que escreva: a decisão tem de ter saído de uma resposta dela, a esta pergunta, dentro do prazo.

-- O plano, versão por versão. O que ela lê é o texto desta linha, e é ele que o agente recebe. Mudou uma letra, é outra versão, sem crivo.
CREATE TABLE IF NOT EXISTS oficina_planos (
  proposta TEXT NOT NULL REFERENCES oficina_propostas (id),
  versao   INTEGER NOT NULL CHECK (versao >= 1),
  texto    TEXT NOT NULL,        -- JSON
  classe   TEXT NOT NULL CHECK (classe IN ('sozinha', 'ok', 'nunca')),
  motivos  TEXT NOT NULL,        -- JSON
  criado   INTEGER NOT NULL,
  PRIMARY KEY (proposta, versao)
);
-- Cada vez que algo é levado a ela. Uma pergunta por versão: não houve resposta válida, essa versão morreu.
CREATE TABLE IF NOT EXISTS oficina_crivos (
  id       TEXT PRIMARY KEY,     -- código sorteado; só aparece na mensagem mandada a ela
  proposta TEXT NOT NULL REFERENCES oficina_propostas (id),
  etapa    TEXT NOT NULL CHECK (etapa IN ('plano', 'resultado')),
  versao   INTEGER NOT NULL,     -- do plano, ou da entrega
  pedido   INTEGER NOT NULL,
  prazo    INTEGER NOT NULL CHECK (prazo > pedido),
  conv     TEXT,
  run      TEXT UNIQUE,          -- a resposta dela, em hermes_runs
  decisao  TEXT CHECK (decisao IN ('aprova', 'recusa', 'muda', 'nada')), -- nada: silêncio, erro ou prazo vencido. Vale como não
  motivo   TEXT,
  fala     TEXT,                 -- o que ela quer dizer a ele
  decidido INTEGER,
  UNIQUE (proposta, etapa, versao)
);
-- O trabalho de preparar, na cópia. A chave é o crivo: uma aprovação abre um preparo só.
CREATE TABLE IF NOT EXISTS oficina_preparos (
  crivo     TEXT PRIMARY KEY REFERENCES oficina_crivos (id),
  proposta  TEXT NOT NULL REFERENCES oficina_propostas (id),
  agente    TEXT NOT NULL UNIQUE, -- conversa do agente (hermes_trabalhos), aberto pela oficina
  aberto    INTEGER NOT NULL,
  desde     INTEGER NOT NULL,    -- começo desta volta: o teto de tempo é por volta; o de gasto é do trabalho todo
  mandado   INTEGER NOT NULL DEFAULT 0, -- última vez que a Rami falou com ele: um "não" do dono anterior a isso já foi atendido
  fim       INTEGER,             -- NULL enquanto ele trabalha
  estado    TEXT NOT NULL DEFAULT 'preparando',
  encerrado INTEGER,             -- quando a oficina desistiu; estado diz por quê
  custo     REAL,
  cobrado   INTEGER NOT NULL DEFAULT 0, -- já pedi a ele a linha que faltava?
  corrigido INTEGER NOT NULL DEFAULT 0, -- última entrega cujo pedido de mudança dela já virou recado
  recado    TEXT,                -- o que falta dizer ao agente; NULL depois que ele recebeu
  tentativas INTEGER NOT NULL DEFAULT 0, tentou INTEGER NOT NULL DEFAULT 0 -- de entregar esse recado: quantas, e quando foi a última
);
CREATE TABLE IF NOT EXISTS oficina_entregas (
  proposta TEXT NOT NULL REFERENCES oficina_propostas (id),
  versao   INTEGER NOT NULL CHECK (versao >= 1),
  crivo    TEXT NOT NULL REFERENCES oficina_preparos (crivo),
  marca    TEXT NOT NULL,        -- o commit, ou a soma dos arquivos da pasta: é isto, e só isto, que passou por ela
  texto    TEXT NOT NULL,        -- JSON
  classe   TEXT NOT NULL CHECK (classe IN ('sozinha', 'ok', 'nunca')),
  motivos  TEXT NOT NULL,        -- JSON
  criada   INTEGER NOT NULL,
  mostrada INTEGER,              -- quando ele viu
  PRIMARY KEY (proposta, versao)
);
-- A palavra dele. O crivo soma, não substitui: sem um "sim" dele aqui, o que é "precisa do OK" não é preparado e nada vai ao ar.
-- É a resposta a uma pergunta só: a que saiu do crivo desta linha (a ideia, ou o resultado, naquela versão). Vale a última: ele pode voltar atrás.
CREATE TABLE IF NOT EXISTS oficina_palavras (
  n         INTEGER PRIMARY KEY AUTOINCREMENT,
  proposta  TEXT NOT NULL REFERENCES oficina_propostas (id),
  crivo     TEXT NOT NULL REFERENCES oficina_crivos (id),
  diz       TEXT NOT NULL CHECK (diz IN ('sim', 'nao', 'depois')),
  frase     TEXT NOT NULL,
  run       TEXT NOT NULL,       -- a mensagem dele, em hermes_runs
  dita      INTEGER NOT NULL,
  em        INTEGER NOT NULL
);

CREATE TRIGGER IF NOT EXISTS oficina_plano_nasce BEFORE INSERT ON oficina_planos WHEN NEW.versao <> COALESCE((SELECT MAX(versao) FROM oficina_planos WHERE proposta = NEW.proposta), 0) + 1
  OR NOT EXISTS (SELECT 1 FROM oficina_propostas WHERE id = NEW.proposta AND escolhida = 1 AND modo = 'noite')
BEGIN SELECT RAISE(ABORT, 'plano só da escolhida da noite, e a versão nova vem depois da última'); END;
CREATE TRIGGER IF NOT EXISTS oficina_plano_fixo BEFORE UPDATE ON oficina_planos BEGIN SELECT RAISE(ABORT, 'plano não se reescreve: faça outra versão'); END;
CREATE TRIGGER IF NOT EXISTS oficina_plano_fica BEFORE DELETE ON oficina_planos BEGIN SELECT RAISE(ABORT, 'a história da oficina não se apaga'); END;

CREATE TRIGGER IF NOT EXISTS oficina_crivo_nasce BEFORE INSERT ON oficina_crivos WHEN NEW.decisao IS NOT NULL OR NEW.motivo IS NOT NULL OR NEW.decidido IS NOT NULL OR NEW.run IS NOT NULL
  OR EXISTS (SELECT 1 FROM oficina_crivos WHERE id = NEW.id OR (proposta = NEW.proposta AND etapa = NEW.etapa AND versao = NEW.versao))
BEGIN SELECT RAISE(ABORT, 'o crivo nasce sem decisão, e uma vez só por versão'); END;
CREATE TRIGGER IF NOT EXISTS oficina_crivo_do_que_existe BEFORE INSERT ON oficina_crivos WHEN NOT (
  (NEW.etapa = 'plano' AND EXISTS (SELECT 1 FROM oficina_planos p WHERE p.proposta = NEW.proposta AND p.versao = NEW.versao AND p.classe <> 'nunca' AND p.versao = (SELECT MAX(versao) FROM oficina_planos WHERE proposta = NEW.proposta)))
  OR (NEW.etapa = 'resultado' AND EXISTS (SELECT 1 FROM oficina_entregas e WHERE e.proposta = NEW.proposta AND e.versao = NEW.versao AND e.classe <> 'nunca' AND e.versao = (SELECT MAX(versao) FROM oficina_entregas WHERE proposta = NEW.proposta))))
BEGIN SELECT RAISE(ABORT, 'só se leva a ela a última versão, e nunca o que é proibido'); END;
CREATE TRIGGER IF NOT EXISTS oficina_crivo_fixo BEFORE UPDATE OF id, proposta, etapa, versao, pedido, prazo ON oficina_crivos BEGIN SELECT RAISE(ABORT, 'a pergunta feita a ela não muda'); END;
CREATE TRIGGER IF NOT EXISTS oficina_crivo_uma_fala BEFORE UPDATE OF conv, run ON oficina_crivos WHEN OLD.run IS NOT NULL OR OLD.decisao IS NOT NULL OR EXISTS (SELECT 1 FROM oficina_crivos WHERE run = NEW.run) -- a troca (OR REPLACE) apagaria a outra pergunta
BEGIN SELECT RAISE(ABORT, 'esta pergunta já tem a resposta dela'); END;
CREATE TRIGGER IF NOT EXISTS oficina_crivo_uma_vez BEFORE UPDATE OF decisao, motivo, fala, decidido ON oficina_crivos WHEN OLD.decisao IS NOT NULL BEGIN SELECT RAISE(ABORT, 'a decisão dela não se reescreve'); END;
-- A prova de que foi ela: a execução é a que o servidor abriu para esta pergunta (o código está no texto), na conversa dela e não na de um agente, e terminou.
CREATE TRIGGER IF NOT EXISTS oficina_crivo_e_dela BEFORE UPDATE OF decisao, motivo, fala, decidido ON oficina_crivos WHEN NEW.decisao IS NOT 'nada' AND (
  NEW.decisao IS NULL OR length(trim(COALESCE(NEW.motivo, ''))) < 10 OR NEW.decidido IS NULL OR NEW.decidido > OLD.prazo OR NEW.decidido < OLD.pedido OR NOT EXISTS (
    SELECT 1 FROM hermes_runs r WHERE r.run_id = OLD.run AND r.conv_id = OLD.conv AND r.status = 'completed' AND r.texto LIKE '[[app]] Oficina noturna%' AND instr(r.texto, OLD.id) > 0
      AND r.conv_id NOT IN (SELECT conv_id FROM hermes_trabalhos)))
BEGIN SELECT RAISE(ABORT, 'sem a resposta da Rami, com motivo e no prazo, não há crivo'); END;
CREATE TRIGGER IF NOT EXISTS oficina_crivo_da_ultima BEFORE UPDATE OF decisao ON oficina_crivos WHEN NEW.decisao = 'aprova' AND OLD.versao <>
  CASE OLD.etapa WHEN 'plano' THEN (SELECT MAX(versao) FROM oficina_planos WHERE proposta = OLD.proposta) ELSE (SELECT MAX(versao) FROM oficina_entregas WHERE proposta = OLD.proposta) END
BEGIN SELECT RAISE(ABORT, 'mudou depois da pergunta: volta para ela'); END;
CREATE TRIGGER IF NOT EXISTS oficina_crivo_fica BEFORE DELETE ON oficina_crivos BEGIN SELECT RAISE(ABORT, 'a história da oficina não se apaga'); END;

-- Preparar pede o crivo desta proposta, na última versão do plano, e o sim dele quando a regra diz "precisa do OK".
CREATE TRIGGER IF NOT EXISTS oficina_preparo_com_crivo BEFORE INSERT ON oficina_preparos WHEN EXISTS (SELECT 1 FROM oficina_preparos WHERE crivo = NEW.crivo) OR NOT EXISTS (
  SELECT 1 FROM oficina_crivos c JOIN oficina_planos p ON p.proposta = c.proposta AND p.versao = c.versao WHERE c.id = NEW.crivo AND c.proposta = NEW.proposta AND c.etapa = 'plano' AND c.decisao = 'aprova'
    AND c.versao = (SELECT MAX(versao) FROM oficina_planos WHERE proposta = c.proposta) AND p.classe <> 'nunca')
BEGIN SELECT RAISE(ABORT, 'sem o crivo da Rami nada é preparado'); END;
CREATE TRIGGER IF NOT EXISTS oficina_preparo_com_ok BEFORE INSERT ON oficina_preparos WHEN
  (SELECT p.classe FROM oficina_crivos c JOIN oficina_planos p ON p.proposta = c.proposta AND p.versao = c.versao WHERE c.id = NEW.crivo) = 'ok'
  AND (SELECT diz FROM oficina_palavras WHERE crivo = NEW.crivo ORDER BY n DESC LIMIT 1) IS NOT 'sim'
BEGIN SELECT RAISE(ABORT, 'esta precisa do sim dele antes de ser preparada'); END;
CREATE TRIGGER IF NOT EXISTS oficina_preparo_fixo BEFORE UPDATE OF crivo, proposta, agente, aberto ON oficina_preparos BEGIN SELECT RAISE(ABORT, 'o preparo é daquele crivo e daquele agente'); END;
CREATE TRIGGER IF NOT EXISTS oficina_preparo_fica BEFORE DELETE ON oficina_preparos BEGIN SELECT RAISE(ABORT, 'a história da oficina não se apaga'); END;

CREATE TRIGGER IF NOT EXISTS oficina_entrega_nasce BEFORE INSERT ON oficina_entregas WHEN NEW.mostrada IS NOT NULL OR NEW.versao <> COALESCE((SELECT MAX(versao) FROM oficina_entregas WHERE proposta = NEW.proposta), 0) + 1
  OR NOT EXISTS (SELECT 1 FROM oficina_preparos WHERE crivo = NEW.crivo AND proposta = NEW.proposta)
BEGIN SELECT RAISE(ABORT, 'entrega só de um preparo desta proposta, e ninguém a viu ainda'); END;
CREATE TRIGGER IF NOT EXISTS oficina_entrega_fixa BEFORE UPDATE OF proposta, versao, crivo, marca, texto, classe, motivos, criada ON oficina_entregas BEGIN SELECT RAISE(ABORT, 'entrega não se reescreve: faça outra versão'); END;
CREATE TRIGGER IF NOT EXISTS oficina_mostrar_com_crivo BEFORE UPDATE OF mostrada ON oficina_entregas WHEN OLD.mostrada IS NOT NULL OR OLD.versao <> (SELECT MAX(versao) FROM oficina_entregas WHERE proposta = OLD.proposta)
  OR NOT EXISTS (SELECT 1 FROM oficina_crivos WHERE proposta = OLD.proposta AND etapa = 'resultado' AND versao = OLD.versao AND decisao = 'aprova')
BEGIN SELECT RAISE(ABORT, 'o resultado passa por ela antes de ser mostrado a ele'); END;
CREATE TRIGGER IF NOT EXISTS oficina_entrega_fica BEFORE DELETE ON oficina_entregas BEGIN SELECT RAISE(ABORT, 'a história da oficina não se apaga'); END;

-- A palavra tem de ser uma mensagem que ele mandou (não do app, não de um agente). Um sim não vale para duas ideias; um não, vale.
CREATE TRIGGER IF NOT EXISTS oficina_palavra_e_dele BEFORE INSERT ON oficina_palavras WHEN length(trim(NEW.frase)) < 1 OR EXISTS (SELECT 1 FROM oficina_palavras WHERE n = NEW.n) OR NOT EXISTS (
    SELECT 1 FROM hermes_runs r WHERE r.run_id = NEW.run AND r.created = NEW.dita AND COALESCE(r.texto, '') <> '' AND r.texto NOT LIKE '[[app]]%' AND r.conv_id NOT IN (SELECT conv_id FROM hermes_trabalhos))
  OR (NEW.diz = 'sim' AND EXISTS (SELECT 1 FROM oficina_palavras WHERE run = NEW.run AND proposta <> NEW.proposta AND diz = 'sim'))
BEGIN SELECT RAISE(ABORT, 'não achei uma mensagem dele que diga isso sobre esta ideia'); END;
-- O sim responde ao que ele viu (a mensagem dela, em hermes_recados), depois de ver e na conversa em que viu. Não há sim de antes: autorizar uma ideia que ela ainda não mostrou não conta.
CREATE TRIGGER IF NOT EXISTS oficina_sim_do_que_viu BEFORE INSERT ON oficina_palavras WHEN NEW.diz = 'sim' AND NOT EXISTS (
  SELECT 1 FROM oficina_crivos c JOIN hermes_runs r ON r.run_id = NEW.run LEFT JOIN hermes_recados h ON h.id = CASE c.etapa WHEN 'plano' THEN 'oficina_ideia_' ELSE 'oficina_pronto_' END || c.id
  WHERE c.id = NEW.crivo AND c.proposta = NEW.proposta AND c.decisao = 'aprova' AND ((r.conv_id = h.conv_id AND r.created >= h.em)
    OR (r.conv_id = (SELECT v FROM kv WHERE k = 'oficina_conversa') AND r.created > (SELECT MIN(dita) FROM oficina_palavras WHERE crivo = c.id)))) -- já tinha respondido a esta mesma pergunta, e mudou de ideia
BEGIN SELECT RAISE(ABORT, 'ele ainda não viu isto, ou respondeu em outro lugar'); END;
CREATE TRIGGER IF NOT EXISTS oficina_palavra_da_ideia BEFORE INSERT ON oficina_palavras WHEN NOT EXISTS (SELECT 1 FROM oficina_crivos WHERE id = NEW.crivo AND proposta = NEW.proposta)
BEGIN SELECT RAISE(ABORT, 'esta pergunta é de outra ideia'); END;
CREATE TRIGGER IF NOT EXISTS oficina_palavra_fixa BEFORE UPDATE ON oficina_palavras BEGIN SELECT RAISE(ABORT, 'a palavra dele não se reescreve'); END;
CREATE TRIGGER IF NOT EXISTS oficina_palavra_fica BEFORE DELETE ON oficina_palavras BEGIN SELECT RAISE(ABORT, 'a história da oficina não se apaga'); END;

-- No ar: o crivo do resultado, o sim dele para este resultado, e exatamente o que passou pelos dois. O gatilho da 0032 (resposta dele, e "nunca" barrado) continua valendo junto.
-- Uma exceção, com nome e uma vez só: a ficha do dono. Os dois a autorizaram antes de o crivo existir, e ela entra no placar pela linha do ensaio. No banco do notebook a frase é a que ele escreveu; aqui, uma no lugar dela: esta migração já foi aplicada lá e não roda de novo.
CREATE TRIGGER IF NOT EXISTS oficina_no_ar_com_crivo BEFORE UPDATE OF aplicada, mudanca ON oficina_propostas WHEN OLD.aplicada IS NOT NULL OR (NOT EXISTS (
  SELECT 1 FROM oficina_entregas e JOIN oficina_crivos c ON c.proposta = e.proposta AND c.etapa = 'resultado' AND c.versao = e.versao AND c.decisao = 'aprova'
  WHERE OLD.modo = 'noite' AND e.proposta = OLD.id AND e.classe <> 'nunca' AND e.versao = (SELECT MAX(versao) FROM oficina_entregas WHERE proposta = OLD.id) AND e.marca = NEW.mudanca
    AND (SELECT diz FROM oficina_palavras WHERE crivo = c.id ORDER BY n DESC LIMIT 1) = 'sim')
  AND NOT (OLD.modo = 'ensaio' AND OLD.escolhida = 1 AND OLD.chave = 'servico:minha-vida-ficha' AND NOT EXISTS (SELECT 1 FROM oficina_propostas WHERE modo = 'ensaio' AND aplicada IS NOT NULL)
    AND EXISTS (SELECT 1 FROM hermes_runs r WHERE r.created >= OLD.criada AND r.texto LIKE 'Autorizo esta ficha; as próximas, só com o crivo%' AND r.conv_id NOT IN (SELECT conv_id FROM hermes_trabalhos))))
BEGIN SELECT RAISE(ABORT, 'no ar só o que passou pela Rami e recebeu o sim dele'); END;
CREATE TRIGGER IF NOT EXISTS oficina_sim_so_dele BEFORE UPDATE OF resposta ON oficina_propostas WHEN OLD.modo = 'noite' AND NEW.resposta = 'aprovada' AND NOT EXISTS (SELECT 1 FROM oficina_palavras WHERE proposta = OLD.id AND diz = 'sim')
BEGIN SELECT RAISE(ABORT, 'o sim é dele: falta a mensagem em que ele disse'); END;
