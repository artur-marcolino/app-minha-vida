# Atualização pelo botão de Ajustes, de verdade e nos dois sentidos: deste para o app de sempre (-Volta: a saída, se o novo precisar ser desfeito) e dele para um mais novo (-Novo), cada vez com coisa por enviar.
# A conta, os dados do computador e o que faltava enviar têm de continuar. Deixa o programa fechado e na versão mais nova.
$apl = "$env:RUNNER_TEMP\mv-servidor\aplicativo"; New-Item -ItemType Directory -Force $apl | Out-Null
# o que o servidor do dono anuncia, com os mesmos campos de publicar-windows.sh
function Publicar($arq, $cod, $ver, [switch]$estragado) { Remove-Item "$apl\*" -Force; Copy-Item $arq "$apl\minha-vida-$cod.msi"; $soma = (Get-FileHash $arq).Hash.ToLower(); if ($estragado) { $soma = '00000000' + $soma.Substring(8) }
  @{ codigo = $cod; nome = $ver; arquivo = "minha-vida-$cod.msi"; tamanho = (Get-Item $arq).Length; sha256 = $soma } | ConvertTo-Json | Set-Content -Encoding utf8NoBOM "$apl\versao-windows.json" }
function SoOInstalador { [void](Invoke-RestMethod "$BASE/teste/cair?ms=1800000&menos=instalador" -Method Post) } # os dados não passam, mas a versão nova ainda baixa
function RedeDeVolta { [void](Invoke-RestMethod "$BASE/teste/cair?ms=0" -Method Post) }
function Quantas($modulo, $titulo) { @((Docs).docs.$modulo.items | Where-Object { $_.title -eq $titulo }).Count }
function SobeUmaVez($modulo, $titulo) { $veio = [bool](Espera { (Quantas $modulo $titulo) -ge 1 } 100); Start-Sleep 3; $veio -and (Quantas $modulo $titulo) -eq 1 }
function Conta { (Select-String '^t=' (Join-Path $DADOS 'dados\sessao.properties')).Line }
function Cfg { Get-Content (Join-Path (Split-Path $PROGRAMA) 'app\Minha Vida.cfg') -Raw }
# Espera a instalação que o próprio programa começou: fecha, troca e abre de novo
function Virou($de, $para, $cod) {
  Confere "a $de vira $para pelo botão de Ajustes" ([bool](Espera { (Instalado).DisplayVersion -eq $para } 180)) "ficou $((Instalado).DisplayVersion)"
  Confere 'uma instalação só, com o mesmo nome' (@(Instalado).Count -eq 1); Confere 'abre sozinho depois' ([bool](Espera { Janela } 90)); Start-Sleep 7; if (-not (Janela)) { SemJanela 'nao-reabriu' 'o programa não voltou depois de atualizar' }; Arrumar
  Confere "é mesmo o código $cod" ((Cfg) -match "mv\.codigo=$cod\s"); Confere 'o instalador baixado não fica no disco' ([bool](Espera { -not (Test-Path (Join-Path $DADOS 'cache\atualizacao\*.msi')) } 30))
}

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
