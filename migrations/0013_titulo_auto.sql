-- Título automático das conversas: 1 = a Estela resume a conversa no nome (muda com o assunto);
-- 0 = o dono renomeou e o nome fica como ele escolheu.
ALTER TABLE hermes_conv ADD COLUMN title_auto INTEGER NOT NULL DEFAULT 1;
