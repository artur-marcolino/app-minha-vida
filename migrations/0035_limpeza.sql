-- Limpeza das conversas de agentes (servidor/limpeza.mjs): 7 dias depois do fim, a conversa sai do Hermes; ficam aqui o título, o pedido e o resultado.
-- limpando = a hora em que o pedido de apagar saiu, até o Hermes responder. limpo = quando a conversa foi apagada. NULL nas duas = conversa inteira.
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco.
ALTER TABLE hermes_trabalhos ADD COLUMN limpando INTEGER;
ALTER TABLE hermes_trabalhos ADD COLUMN limpo INTEGER;
