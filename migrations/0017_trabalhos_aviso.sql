-- A notícia de um trabalho que terminou ou falhou: a Rami conta na conversa e o celular recebe a notificação.
-- aviso: NULL (terminou antes desta versão, ou o dono parou) | pendente | enviando | dado
ALTER TABLE hermes_trabalhos ADD COLUMN aviso TEXT;
ALTER TABLE hermes_trabalhos ADD COLUMN aviso_em INTEGER;
