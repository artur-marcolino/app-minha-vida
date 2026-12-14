-- Escopo de permissão escolhido pelo dono em cada envio da Estela (smart, manual ou yolo).
-- Vale apenas para a execução registrada nesta linha; nunca altera o perfil global do Hermes.
ALTER TABLE hermes_runs ADD COLUMN modo TEXT NOT NULL DEFAULT 'smart';
