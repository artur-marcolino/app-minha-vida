# Os números antes da mudança (fluxo A)

Medidos em 23/12/2026, no notebook de sempre (12 núcleos, 14 GB), com o emulador ligado e parado. Commit `af88fff`, antes de qualquer alteração. Servem de base para a comparação do teste do fluxo.

**De onde parte:** `/saude` responde `d949e74bdf`. Os apps publicados (Android código 6 e o `.msi` 1.4.0, sha256 `38bbd79e…1560`) saíram de `af88fff`, dois commits à frente no mesmo ramo (`nativo-avisos`), que não mexem no servidor. O ramo novo nasce de `af88fff`: é o que está no ar inteiro, e em `d949e74` a prova do Windows ainda falhava.

## Notebook

| O quê | Segundos |
|---|---|
| `bancada.sh compilar`, pasta nova, com o que o Gradle já guardou | 13 |
| `bancada.sh compilar`, sem mudança nenhuma | 1 |
| `bancada.sh compilar`, depois de mexer numa regra do núcleo | 11 |
| `bancada.sh compilar`, depois de mexer numa tela | 15 |
| `bancada.sh compilar`, tudo de novo, sem nada guardado | 50 |
| APK encolhido (`assembleProva`) e programa do Linux | 8 |
| `npm test` (265 testes do servidor) | 2 |

Testes: 117 do núcleo e 14 do computador, dos quais 5 só rodam no Windows. Nenhum teste de tela.

Os roteiros do emulador das entregas passadas não estão no repositório: cada agente escreveu os seus numa pasta temporária. Pelos registros deles, uma área leva de 1 a 9 minutos (22 rodadas somam 1h32).

## Windows no GitHub (fluxo `computador`)

| Commit | Resultado | Windows (min) | Linux e Android (min) |
|---|---|---|---|
| 34a2bea | cancelada | 26,9 | 4,6 |
| 3d29da5 | falhou | 14,5 | 5,2 |
| 354dff4 | falhou | 15,5 | 4,9 |
| 34d5a2a | falhou | 5,0 | 4,7 |
| 496f928 | falhou | 4,0 | 4,6 |
| 29c3587 | falhou | 4,6 | 3,9 |
| b6efff2 | falhou | 8,3 | 4,7 |
| d35206a | cancelada por um envio novo | 1,2 | 1,0 |
| e268efb | falhou | 7,3 | 3,8 |
| 3211ebb | passou | 9,2 | 4,4 |
| d949e74 | falhou | 16,5 | 4,9 |
| 5b760da | falhou | 15,5 | 5,5 |
| af88fff | passou | 12,2 | 4,1 |

Treze rodadas: 2 passaram, 9 falharam, 2 canceladas. Na última, que passou: testes e instalador 4min16, segundo instalador 32 s, instalar, usar, atualizar e desinstalar 6min29.

## O fluxo A, para repetir

1. Fazer as funções e compilar com `bancada.sh compilar`.
2. Roteiro próprio no emulador com `bancada.sh usar`, e no computador com `tela-pc.sh`.
3. Enviar o ramo: cada envio roda a prova inteira do Windows, e um envio novo no mesmo ramo cancela o anterior.
4. No fim, `npm test`, o APK encolhido e a última rodada verde do Windows.

Os três comandos continuam como estavam. Para rodar o fluxo A depois desta mudança, envie sempre para um ramo `completo/<nome>` (ou `nativo`), que faz exatamente o de antes, inclusive cancelar.

## Depois das etapas 2 a 4

Na mesma máquina: `bancada.sh rapido` leva cerca de 8 s quando só as fotos mudam e 1 s sem mudança.
