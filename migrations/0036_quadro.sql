-- O Quadro: ideias guardadas, a ordem da fila, a espera que dá tempo de desfazer, o que saiu do quadro, os ajudantes e o robô de cada agente.
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco (ela ignora estas colunas e a tabela).
CREATE TABLE IF NOT EXISTS quadro_ideias (
  id TEXT PRIMARY KEY,      -- escolhido pelo aparelho: o mesmo envio duas vezes não vira duas ideias
  titulo TEXT NOT NULL,
  texto TEXT NOT NULL,      -- o pedido inteiro que o agente vai receber
  porque TEXT NOT NULL DEFAULT '',
  de TEXT NOT NULL DEFAULT 'dono', -- dono | rami
  conversa TEXT,            -- de onde veio; vazio = nasce uma conversa quando o agente começar
  oficio TEXT,
  peso TEXT,
  agente TEXT,              -- o agente que ela já teve: começar de novo é com o mesmo
  criada INTEGER NOT NULL,
  comecou INTEGER,          -- virou agente
  fora INTEGER              -- descartada
);
CREATE INDEX IF NOT EXISTS quadro_ideias_vivas ON quadro_ideias (fora, comecou, criada);
ALTER TABLE hermes_trabalhos ADD COLUMN ordem REAL;     -- lugar na fila que o dono escolheu; NULL = hora de chegada
ALTER TABLE hermes_trabalhos ADD COLUMN espera_ate INTEGER; -- não começa antes disto (ms): é o tempo de desfazer
ALTER TABLE hermes_trabalhos ADD COLUMN antes TEXT;     -- JSON: como estava antes da última ação do quadro, para desfazer
ALTER TABLE hermes_trabalhos ADD COLUMN fora INTEGER;   -- saiu do quadro; a conversa e o resultado ficam
ALTER TABLE hermes_trabalhos ADD COLUMN cor TEXT;       -- o robô dele, para sempre
ALTER TABLE hermes_trabalhos ADD COLUMN oficio TEXT;
ALTER TABLE hermes_trabalhos ADD COLUMN ajudantes TEXT; -- JSON: a última leva de ajudantes e o que cada um devolveu
