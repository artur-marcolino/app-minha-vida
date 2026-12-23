-- Uma Rami só, com agentes (RAMI_UNA). Só acrescenta colunas: a versão anterior continua funcionando com este banco.
-- modo: permissão da conversa, que vale até o dono mudar e é a mesma para os agentes dela. smart | manual | yolo
ALTER TABLE hermes_conv ADD COLUMN modo TEXT NOT NULL DEFAULT 'smart';
-- pedido: o pedido de aprovação aberto nesta execução, para avisar o celular uma vez por pedido
ALTER TABLE hermes_runs ADD COLUMN pedido TEXT;
-- registro de cada agente: com que modelo trabalha, o que fazia por último e quando deu sinal
ALTER TABLE hermes_trabalhos ADD COLUMN modelo TEXT;
ALTER TABLE hermes_trabalhos ADD COLUMN esforco TEXT;
ALTER TABLE hermes_trabalhos ADD COLUMN etapa TEXT;
ALTER TABLE hermes_trabalhos ADD COLUMN ultima INTEGER;
