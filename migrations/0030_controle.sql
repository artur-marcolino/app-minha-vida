-- Controle: o que mudou nos ajustes do Hermes e do app, quem mudou, e os pedidos da Rami. Número 0030 de propósito: outra oficina usa os 0022 em diante.
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco. Valor de senha nunca entra aqui, só "configurado" ou "faltando".
CREATE TABLE IF NOT EXISTS controle_hist (
  n        INTEGER PRIMARY KEY AUTOINCREMENT,
  em       INTEGER NOT NULL,
  tipo     TEXT NOT NULL DEFAULT 'ajuste',   -- ajuste | chave | pausa | reinicio | agendada | copia
  ajuste   TEXT,                             -- id do ajuste, ou o nome da chave quando tipo = chave
  nome     TEXT NOT NULL,
  de       TEXT,                             -- valor em JSON, para desfazer
  para     TEXT,
  de_txt   TEXT,
  para_txt TEXT,
  volta    TEXT,                             -- como estava no arquivo do Hermes, [[chave, valor ou null]], para desfazer igual
  quem     TEXT NOT NULL,                    -- dono | rami | fora
  conv     TEXT,
  porque   TEXT,
  vale     TEXT NOT NULL DEFAULT 'H',        -- H | M | A | C | R | ?
  valeu    INTEGER,                          -- quando passou a valer; NULL = ainda espera
  desfeita INTEGER,
  volta_de INTEGER,                          -- esta linha desfaz a linha n
  pedido   TEXT
);
CREATE INDEX IF NOT EXISTS controle_hist_ajuste ON controle_hist (ajuste, n);

-- A Rami pede, o dono responde. Só a sessão dele muda o estado para sim: o token dela só cria.
CREATE TABLE IF NOT EXISTS controle_pedidos (
  id         TEXT PRIMARY KEY,
  em         INTEGER NOT NULL,
  sessao     TEXT,
  conv       TEXT,
  ajuste     TEXT NOT NULL,
  de         TEXT,
  para       TEXT,
  de_txt     TEXT,
  para_txt   TEXT,
  porque     TEXT,
  estado     TEXT NOT NULL DEFAULT 'aberto', -- aberto | indo | sim | nao | vencido
  respondido INTEGER,
  hist       INTEGER
);
CREATE INDEX IF NOT EXISTS controle_pedidos_estado ON controle_pedidos (estado, em);
