-- Última entrega de subagentes que o app já mandou o Hermes continuar (id da mensagem no histórico).
-- Evita continuar duas vezes quando há mais de uma tela aberta.
ALTER TABLE hermes_conv ADD COLUMN continuou TEXT;
