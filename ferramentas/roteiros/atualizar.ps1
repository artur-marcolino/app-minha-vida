# Atualização pelo botão de Ajustes, de verdade e nos dois sentidos: deste para o app de sempre (-Volta: a saída, se o novo precisar ser desfeito) e dele para um mais novo (-Novo), cada vez com coisa por enviar.
# A conta, os dados do computador e o que faltava enviar têm de continuar. Deixa o programa fechado e na versão mais nova.
. (Join-Path (Split-Path $PSScriptRoot) 'atualizar-pecas.ps1')

if (Janela) { Registro; Fechar }
$v0 = (Instalado).DisplayVersion; $conta0 = Conta; $marca = Join-Path $DADOS 'dados\marca-da-prova.txt'; Set-Content $marca 'fica'
Write-Host '== um arquivo que não é o anunciado'
Publicar $Volta 98 '2.98.0' -estragado; Abrir; Tecla '^,'; Start-Sleep 4; Foto 'ajustes'; Clicar 744 672; Start-Sleep 20; Foto 'arquivo-errado'; Confere 'recusa um instalador trocado e continua aberto' ((Instalado).DisplayVersion -eq $v0 -and [bool](Janela)); if (Janela) { Fechar }

Write-Host '== para o app de sempre, com uma nota por enviar'
Publicar $Volta 98 '2.98.0'; Abrir; Confere 'reabre com a sessão' ((Conta) -eq $conta0); SoOInstalador; Tecla '^4'; Start-Sleep 1; Tecla 'n'; Start-Sleep 1; Tecla 'Presa na volta'; Tecla '{ENTER}'; Tecla 'escrita sem rede'; Start-Sleep 2; Tecla '{ESC}'
Tecla '^,'; Start-Sleep 4; Foto 'ajustes-certo'; Clicar 744 672; Start-Sleep 2; Foto 'voltando'; Virou $v0 '2.98.0' 98; Foto 'volta-sem-rede'
Confere 'abre na mesma conta, sem entrar de novo' ((Conta) -eq $conta0); Confere 'é o app de sempre' (-not ((Cfg) -match 'mv\.troca')); Confere 'os dados do computador ficaram' ((Get-Content $marca) -eq 'fica')
RedeDeVolta; Confere 'a nota que faltava enviar sobe, uma vez' (SobeUmaVez 'notes' 'Presa na volta')

Write-Host '== do app de sempre para um mais novo, com uma tarefa por enviar'
Publicar $Novo 99 '2.99.0'; SoOInstalador; Clicar 760 600; Tecla '^4'; Start-Sleep 1; Clicar 444 142; Tecla 'Presa na ida'; Tecla '{ENTER}'; Start-Sleep 2; Foto 'sempre-tarefa'
Tecla '^,'; Start-Sleep 4; Foto 'sempre-ajustes'; Clicar 640 510; Start-Sleep 2; Foto 'indo'; Virou '2.98.0' '2.99.0' 99; Foto 'ida-sem-rede'
Confere 'abre na mesma conta, sem entrar de novo' ((Conta) -eq $conta0); Confere 'é o app novo' ((Cfg) -match 'mv\.troca=1'); Confere 'os dados do computador ficaram' ((Get-Content $marca) -eq 'fica')
RedeDeVolta; Confere 'a tarefa que faltava enviar sobe, uma vez' (SobeUmaVez 'tasks' 'Presa na ida'); Tecla '^4'; Start-Sleep 2; Foto 'notas-depois'; Confere 'e a nota continua uma só' ((Quantas 'notes' 'Presa na volta') -eq 1)
Registro; Fechar; SemErros 'depois de atualizar'
