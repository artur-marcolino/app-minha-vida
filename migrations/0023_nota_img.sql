-- Imagens dentro das notas. O conteúdo fica na pasta dos arquivos (chave = id); o texto da nota só leva ![Foto](imagem:<id>).
-- Tabela própria: hermes_arq apaga sozinha o que não é de uma conversa. Só acrescenta: a versão anterior funciona com este banco.
CREATE TABLE IF NOT EXISTS nota_img (
  id      TEXT PRIMARY KEY, -- escolhido pelo aparelho: a foto tirada sem rede já tem nome
  tipo    TEXT NOT NULL,
  tamanho INTEGER NOT NULL,
  criado  INTEGER NOT NULL,
  solta   INTEGER           -- desde quando nenhuma nota nem proposta usa; 30 dias depois é apagada
);
