-- Custo equivalente na API: tokens de cada execução (JSON com input/output/cache) e o modelo pedido pelo app
-- (vazio = o padrão do computador). O app mostra quanto a resposta custaria pagando a API, só como referência.
ALTER TABLE hermes_runs ADD COLUMN uso TEXT;
ALTER TABLE hermes_runs ADD COLUMN modelo TEXT;
