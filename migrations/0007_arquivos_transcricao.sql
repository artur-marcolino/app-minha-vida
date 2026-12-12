-- Mensagens de voz: o texto que o Hermes transcreveu no computador, para o app mostrar embaixo do áudio.
ALTER TABLE hermes_arq ADD COLUMN transcricao TEXT;
