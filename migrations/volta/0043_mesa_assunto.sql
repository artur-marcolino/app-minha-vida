-- Desfaz 0043_mesa_assunto.sql. Não é preciso para voltar o servidor: a versão antiga ignora tudo isto. Só com o servidor parado e uma cópia feita antes.
ALTER TABLE mesa_respostas DROP COLUMN assunto;
DELETE FROM mesa_telas WHERE tela = 'bancada';
DELETE FROM d1_migrations WHERE name = '0043_mesa_assunto.sql';
