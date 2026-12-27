-- Agente retomado também espera na fila (vaga e memória). retomar = o que dizer a ele quando começar; NULL = agente novo, começa pelo pedido.
-- Fica guardado até ser entregue: parar e retomar de novo soma os textos. Só acrescenta: a versão anterior continua funcionando com este banco.
ALTER TABLE hermes_trabalhos ADD COLUMN retomar TEXT;
