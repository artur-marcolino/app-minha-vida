-- A Mesa do computador (src/assunto.js): o assunto de cada resposta, gravado junto dela. Vazio = ainda não olhado; '' = vale o nome da conversa.
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco. Para voltar: migrations/volta/0043_mesa_assunto.sql.
ALTER TABLE mesa_respostas ADD COLUMN assunto TEXT;
