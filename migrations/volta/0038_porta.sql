-- Desfaz 0038_porta.sql. Não é preciso para voltar o servidor: a versão antiga ignora tudo isto. Só com o servidor parado e uma cópia feita antes.
-- O que ele levou de uma conversa para outra volta a aparecer onde foi escrito: nada do Hermes foi apagado.
DROP TABLE IF EXISTS porta_avisos;
DROP TABLE IF EXISTS porta_levadas;
DROP TABLE IF EXISTS porta_falas;
ALTER TABLE hermes_runs DROP COLUMN trecho;
DELETE FROM d1_migrations WHERE name = '0038_porta.sql';
