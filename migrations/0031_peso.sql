-- Fila por peso: 'pesado' = o agente vai passar quase todo o tempo com programa pesado (celular simulado, compilação, vídeo, navegador sem tela). Só um deles trabalha por vez.
-- NULL = leve, que é o normal e o que valia para todos até aqui. Se um leve abrir algo pesado no meio, quem organiza a vez é o vigia do notebook (servidor/memoria/vigia.py).
-- Só acrescenta: a versão anterior do servidor continua funcionando com este banco.
ALTER TABLE hermes_trabalhos ADD COLUMN peso TEXT;
