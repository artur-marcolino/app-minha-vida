-- Estado das execuções para o app saber, mesmo depois de fechado e aberto de novo, o que está trabalhando e o que
-- está na fila: texto (início da mensagem do dono), situação vista por último e quando terminou.
ALTER TABLE hermes_runs ADD COLUMN texto TEXT;
ALTER TABLE hermes_runs ADD COLUMN status TEXT;
ALTER TABLE hermes_runs ADD COLUMN fim INTEGER;
CREATE INDEX IF NOT EXISTS hermes_runs_aberto ON hermes_runs (conv_id, fim);
