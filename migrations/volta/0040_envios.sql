-- Desfaz 0040_envios.sql. Não é preciso para voltar o servidor: a versão antiga ignora tudo isto. Só com o servidor parado e uma cópia feita antes.
DROP TABLE IF EXISTS hermes_pedidos;
DROP TABLE IF EXISTS envios;
DELETE FROM d1_migrations WHERE name = '0040_envios.sql';
