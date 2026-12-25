-- A notícia de um agente é uma mensagem da Rami, e só conta como dada depois de escrita. Só acrescenta: a versão anterior continua funcionando com este banco.
-- aviso (hermes_trabalhos): NULL | pendente | enviando | escrevendo (a Rami está respondendo em aviso_run) | dado | reserva (ela não conseguiu; saiu por hermes_recados)
ALTER TABLE hermes_trabalhos ADD COLUMN aviso_run TEXT;
ALTER TABLE hermes_trabalhos ADD COLUMN aviso_vezes INTEGER NOT NULL DEFAULT 0;
CREATE INDEX IF NOT EXISTS hermes_trabalhos_aviso ON hermes_trabalhos (aviso, fim);
-- Mensagens que o servidor escreve na conversa em nome da Rami, sem passar pelo modelo. Entram no histórico na hora de mostrar.
-- tipo: fim (reserva da notícia de um agente) | ok (um agente parou e espera a aprovação do dono)
CREATE TABLE IF NOT EXISTS hermes_recados (
  id       TEXT PRIMARY KEY,
  conv_id  TEXT NOT NULL,
  tipo     TEXT NOT NULL,
  texto    TEXT NOT NULL,
  em       INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS hermes_recados_conv ON hermes_recados (conv_id, em);
