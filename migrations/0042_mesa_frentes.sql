-- A Mesa do celular (src/frentes.js): de que frente é cada coisa, o que ele já viu, o nome que diz o que é e o destaque que a Rami põe.
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco. Para voltar: migrations/volta/0042_mesa_frentes.sql.
CREATE TABLE IF NOT EXISTS mesa_marcas (
  id       TEXT PRIMARY KEY,   -- a peça (pc_...) ou a fala (fl_ + run)
  vista    INTEGER,            -- quando ele leu ou abriu
  fora     INTEGER,            -- "Não precisa": deixou de esperar por ele
  guardada INTEGER,            -- a fala saiu da tela; continua em Respostas
  nome     TEXT,               -- o título que o arquivo traz dentro; vazio = foi lido e não tem
  em       INTEGER NOT NULL
);
CREATE TABLE IF NOT EXISTS mesa_frentes (
  id    TEXT PRIMARY KEY,      -- a conversa, ou a conversa + ':' + nome quando ela tem mais de uma frente
  conv  TEXT NOT NULL,
  nome  TEXT,                  -- vazio: vale o título da conversa
  icone TEXT NOT NULL,         -- vazio: as duas primeiras letras do nome
  cor   TEXT NOT NULL,
  em    INTEGER NOT NULL       -- a última vez que apareceu: frente parada devolve o par ícone e cor
);
CREATE TABLE IF NOT EXISTS mesa_destaques (
  id     TEXT PRIMARY KEY,     -- da conversa e do nome: a versão nova entra no lugar da antiga
  run_id TEXT NOT NULL,
  conv   TEXT NOT NULL,
  frente TEXT NOT NULL,
  alvo   TEXT NOT NULL,        -- arquivo (arq_), peça (pc_) ou agente
  nome   TEXT NOT NULL,
  diz    TEXT NOT NULL,
  quer   TEXT NOT NULL,        -- vazio: só informa
  estado TEXT,                 -- nulo = sem resposta; aprovado, mudar, recolhido
  em     INTEGER NOT NULL
);
