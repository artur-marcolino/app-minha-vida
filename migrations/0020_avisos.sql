-- A notificação mostra a mensagem e deixa aprovar dela mesma. Só acrescenta: a versão anterior continua funcionando com este banco.
-- saida: o começo da resposta, já limpo para a notificação (src/avisos.js). '' = terminou sem texto. NULL = ainda não se sabe
ALTER TABLE hermes_runs ADD COLUMN saida TEXT;
-- pedido_dados: o que o pedido de aprovação aberto quer fazer, em JSON {motivo, comando}, sem segredos e cortado
ALTER TABLE hermes_runs ADD COLUMN pedido_dados TEXT;
-- versao: o que o aparelho entende. 1 = só abre a conversa; 2 = texto, botões de aprovação e retirada do aviso já respondido
ALTER TABLE push_subs ADD COLUMN versao INTEGER NOT NULL DEFAULT 1;
