-- Arquivos das conversas com o Hermes (fotos e documentos que o dono anexa, e arquivos que o Hermes manda).
-- O conteúdo fica no KV (binding ARQUIVOS, chave = id); aqui só os dados para listar, conferir dono e limitar espaço.
CREATE TABLE IF NOT EXISTS hermes_arq (
  id      TEXT PRIMARY KEY,
  conv_id TEXT NOT NULL,
  origem  TEXT NOT NULL,          -- 'dono' ou 'hermes'
  nome    TEXT NOT NULL,
  tipo    TEXT NOT NULL,          -- tipo MIME normalizado
  tamanho INTEGER NOT NULL,
  criado  INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS hermes_arq_conv ON hermes_arq (conv_id, criado);
CREATE INDEX IF NOT EXISTS hermes_arq_criado ON hermes_arq (criado);
