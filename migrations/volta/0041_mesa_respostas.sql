-- Desfaz 0041_mesa_respostas.sql. Não é preciso para voltar o servidor: a versão antiga ignora tudo isto. Só com o servidor parado e uma cópia feita antes.
DROP TABLE IF EXISTS mesa_respostas;
DELETE FROM d1_migrations WHERE name = '0041_mesa_respostas.sql';
