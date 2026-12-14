-- Serializa escolhas de aprovação por execução (cron YOLO x ação explícita do dono).
-- escolha_claim guarda a chave única do detentor atual; escolha_ate define a expiração curta de recuperação.
ALTER TABLE hermes_runs ADD COLUMN escolha_claim TEXT;
ALTER TABLE hermes_runs ADD COLUMN escolha_ate INTEGER;
