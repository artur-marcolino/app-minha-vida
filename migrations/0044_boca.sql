-- Boca rápida: o que a Rami disse pelo Sonnet na conversa por voz. O Hermes não conhece estas trocas: a tela as junta na ordem, e a próxima mensagem conta ao Opus (src/boca.js).
-- tipo: leve (ele respondeu), andamento (o Opus trabalhava), olhar (o "vou olhar" de uma fala do Opus, em run_id). contada: a execução do Opus que já soube. errou: ele disse "passa para o Opus".
CREATE TABLE IF NOT EXISTS boca_falas (id TEXT PRIMARY KEY, conv_id TEXT NOT NULL, run_id TEXT, tipo TEXT NOT NULL, fala TEXT NOT NULL, resposta TEXT NOT NULL DEFAULT '', em INTEGER NOT NULL, fim INTEGER, usd REAL, contada TEXT, errou INTEGER NOT NULL DEFAULT 0);
CREATE INDEX IF NOT EXISTS boca_falas_conv ON boca_falas (conv_id, em);
