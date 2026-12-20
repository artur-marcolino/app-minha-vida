-- Chat local: conversa simples com um modelo no Ollama do computador do dono (src/local.js).
-- Sem ferramentas, sem memória e sem acesso aos dados do app. msgs = JSON [{papel:'eu'|'modelo', texto, em}].
CREATE TABLE IF NOT EXISTS local_conv (
  id TEXT PRIMARY KEY,
  titulo TEXT NOT NULL DEFAULT 'Nova conversa',
  modelo TEXT NOT NULL,
  criada INTEGER NOT NULL,
  atualizada INTEGER NOT NULL,
  msgs TEXT NOT NULL DEFAULT '[]'
);
CREATE INDEX IF NOT EXISTS local_conv_atualizada ON local_conv (atualizada DESC);
