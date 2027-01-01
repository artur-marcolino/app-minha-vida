-- Desfaz 0044_boca.sql. Não é preciso para voltar o servidor: a versão antiga ignora a tabela. Só com o servidor parado e uma cópia feita antes.
DROP TABLE IF EXISTS boca_falas;
DELETE FROM d1_migrations WHERE name = '0044_boca.sql';
