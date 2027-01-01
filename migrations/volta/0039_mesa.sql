-- Desfaz 0039_mesa.sql. Não é preciso para voltar o servidor: a versão antiga ignora tudo isto. Só com o servidor parado e uma cópia feita antes.
-- Some a arrumação da mesa e o que ele editou dentro das peças. Conversas, arquivos, tarefas e agentes não moram aqui e ficam.
DROP TABLE IF EXISTS mesa_falas;
DROP TABLE IF EXISTS mesa_telas;
DROP TABLE IF EXISTS mesa_pecas;
ALTER TABLE porta_falas DROP COLUMN mesa;
DELETE FROM d1_migrations WHERE name = '0039_mesa.sql';
