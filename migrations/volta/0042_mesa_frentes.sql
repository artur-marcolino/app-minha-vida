-- Desfaz 0042_mesa_frentes.sql. Não é preciso para voltar o servidor: a versão antiga ignora tudo isto. Só com o servidor parado e uma cópia feita antes.
DROP TABLE IF EXISTS mesa_marcas;
DROP TABLE IF EXISTS mesa_frentes;
DROP TABLE IF EXISTS mesa_destaques;
DELETE FROM kv WHERE k IN ('mesa_aberta', 'mesa_estreia');
DELETE FROM d1_migrations WHERE name = '0042_mesa_frentes.sql';
