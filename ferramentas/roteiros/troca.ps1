# A troca num Windows de verdade: o programa que o dono tem hoje (-Antigo, o instalador publicado) vira o app novo (-Troca) pelo botão de Ajustes, com coisa por enviar; depois o de sempre volta (-Volta, com número maior), pelo botão do app novo.
# O tempo todo o "Minha Vida Novo" de teste (-Lado) fica instalado e aberto: não pode atrapalhar nem ser mexido. O mesmo percurso no Linux, sem o botão: troca.pc.sh, na junção.
if (-not ($Antigo -and $Troca -and $Volta -and $Lado)) { Write-Host '       faltam instaladores: a troca não foi provada'; if ($Rapido) { Confere 'vieram os quatro instaladores da troca' $false }; return }
. (Join-Path (Split-Path $PSScriptRoot) 'novo-comum.ps1')
$apl = "$env:RUNNER_TEMP\mv-servidor\aplicativo"; New-Item -ItemType Directory -Force $apl | Out-Null
$deSempre = @{ NOME = 'Minha Vida'; PROGRAMA = $PROGRAMA; DADOS = $DADOS; ESQUEMA = 'app.minhavida.pc' }
$deTeste = @{ NOME = 'Minha Vida Novo'; PROGRAMA = (Join-Path $env:LOCALAPPDATA 'Minha Vida Novo\Minha Vida Novo.exe'); DADOS = (Join-Path $env:LOCALAPPDATA 'Minha Vida Dados-novo-teste'); ESQUEMA = 'app.minhavida.pc.novo' }
# o que o servidor do dono anuncia, com os mesmos campos de publicar-windows.sh
function Publicar($arq, $cod, $ver, [switch]$estragado) { Remove-Item "$apl\*" -Force; Copy-Item $arq "$apl\minha-vida-$cod.msi"; $soma = (Get-FileHash $arq).Hash.ToLower(); if ($estragado) { $soma = '00000000' + $soma.Substring(8) }
  @{ codigo = $cod; nome = $ver; arquivo = "minha-vida-$cod.msi"; tamanho = (Get-Item $arq).Length; sha256 = $soma } | ConvertTo-Json | Set-Content -Encoding utf8NoBOM "$apl\versao-windows.json" }
function SoOInstalador { [void](Invoke-RestMethod "$BASE/teste/cair?ms=1800000&menos=instalador" -Method Post) } # os dados não passam, mas a versão nova ainda baixa
function RedeDeVolta { [void](Invoke-RestMethod "$BASE/teste/cair?ms=0" -Method Post) }
function Quantas($modulo, $titulo) { @((Docs).docs.$modulo.items | Where-Object { $_.title -eq $titulo }).Count }
function SobeUmaVez($modulo, $titulo) { $veio = [bool](Espera { (Quantas $modulo $titulo) -ge 1 } 100); Start-Sleep 3; $veio -and (Quantas $modulo $titulo) -eq 1 }
function NoDisco($modulo, $texto) { [bool](Select-String -SimpleMatch -Quiet $texto (Join-Path $DADOS "dados\docs\$modulo.json") -ErrorAction SilentlyContinue) }
function Conta { (Select-String '^t=' (Join-Path $DADOS 'dados\sessao.properties')).Line }
function Ajustados { (Docs).docs.ajustes.items | ConvertTo-Json -Compress -Depth 9 }
function Cfg { Get-Content (Join-Path (Split-Path $PROGRAMA) 'app\Minha Vida.cfg') -Raw }
function DeTesteIgual($quando) { $e = $deTeste; Confere "o de teste, ao lado, continua igual $quando" ((Get-FileHash $e.PROGRAMA).Hash -eq $exeTeste -and (Instalado 'Minha Vida Novo').DisplayVersion -eq $vTeste -and (Select-String '^t=' (Join-Path $e.DADOS 'dados\sessao.properties')).Line -eq $contaTeste -and [bool](Get-Process 'Minha Vida Novo' -ErrorAction SilentlyContinue)) }
# Espera a instalação que o próprio programa começou: fecha, troca e abre de novo
function Virou($de, $para, $cod) {
  Confere "a $de vira $para pelo botão de Ajustes" ([bool](Espera { (Instalado).DisplayVersion -eq $para } 180)) "ficou $((Instalado).DisplayVersion)"
  Confere 'uma instalação só, com o mesmo nome' (@(Instalado).Count -eq 1); Confere 'abre sozinho depois' ([bool](Espera { Janela } 90)); Start-Sleep 7; if (-not (Janela)) { SemJanela 'nao-reabriu' 'o programa não voltou depois de atualizar' }; Arrumar
  Confere "é mesmo o código $cod" ((Cfg) -match "mv\.codigo=$cod\s"); Confere 'o instalador baixado não fica no disco' ([bool](Espera { -not (Test-Path (Join-Path $DADOS 'cache\atualizacao\*.msi')) } 30))
}

Set-TimeZone -Id 'E. South America Standard Time' # o fuso dele: a Agenda e o VR contam os dias daqui
Write-Host '== o de teste ao lado, com a conta, aberto e minimizado'
if (Janela) { Fechar }; $u = Start-Process msiexec -ArgumentList '/x', (Instalado).PSChildName, '/qn', '/norestart' -Wait -PassThru; Remove-Item $DADOS -Recurse -Force -ErrorAction SilentlyContinue; Confere 'a prova começa sem o programa e sem dados' ($u.ExitCode -eq 0 -and -not (Test-Path $PROGRAMA) -and -not (Test-Path $DADOS))
Instalar $Lado 'de-teste'; Trocar $deTeste; $sessaoNova = Join-Path $DADOS 'dados\sessao.properties'; Entrar 'de-teste'; Tecla 'conversa no de teste'; Tecla '{ENTER}'; Confere 'o de teste conversa' (Chegou 'conversa no de teste')
$exeTeste = (Get-FileHash $PROGRAMA).Hash; $vTeste = (Instalado 'Minha Vida Novo').DisplayVersion; $contaTeste = Conta; [void][Tela]::ShowWindow((Janela).MainWindowHandle, 6); Trocar $deSempre

Write-Host '== o que o dono tem hoje'
Instalar $Antigo 'publicado'; $v0 = (Instalado).DisplayVersion; Confere "instalado o publicado para Windows, a $v0" ($v0 -eq '1.6.0' -and (Cfg) -match 'mv\.codigo=9\s')
Abrir; Clicar 683 630; $sessao = Join-Path $DADOS 'dados\sessao.properties'; Confere 'entra na conta pelo navegador' ([bool](Espera { (Test-Path $sessao) -and (Select-String -Quiet '^t=dpapi' $sessao) } 45)); Start-Sleep 3
Get-Process msedge, chrome, firefox -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue; Start-Sleep 1; Arrumar
Cena 'teto=4100' 'nota'; Clicar 760 600; Tecla '^4'; Start-Sleep 1; Clicar 444 142; Tecla 'Criada na 1.6.0'; Tecla '{ENTER}'; Confere 'uma tarefa chega ao servidor' (SobeUmaVez 'tasks' 'Criada na 1.6.0'); Foto 'hoje-tarefas'; Tecla '^5'; Start-Sleep 2; Foto 'hoje-notas'
$conta0 = Conta; $guardado = Ajustados; Set-Content (Join-Path $DADOS 'dados\marca-da-prova.txt') 'fica'; Confere 'a conta já guarda um teto e a regra do VR' ($guardado -match '4100' -and (Tem 'vr' { $_.id -eq 'ajustes' -and $_.valor -eq 1800 }))

Write-Host '== a troca, pelo botão, com uma tarefa por enviar'
Publicar $Troca 11 '2.0.0'; SoOInstalador; Tecla '^4'; Start-Sleep 1; Clicar 444 142; Tecla 'Presa na troca'; Tecla '{ENTER}'; Start-Sleep 2; Foto 'presa'
Tecla '^,'; Start-Sleep 4; Foto 'hoje-ajustes'; Clicar 640 510; Start-Sleep 2; Foto 'atualizando'; Virou $v0 '2.0.0' 11; Foto 'troca-sem-rede'
Confere 'abre na mesma conta, sem entrar de novo' ((Conta) -eq $conta0); Confere 'com os dados que estavam no computador' ((Get-Content (Join-Path $DADOS 'dados\marca-da-prova.txt')) -eq 'fica'); Confere 'e a tarefa presa guardada no disco' (NoDisco 'tasks' 'Presa na troca'); Confere 'é o app novo, no lugar do de sempre' ((Cfg) -match 'mv\.troca=1'); DeTesteIgual 'depois da troca'
RedeDeVolta; Confere 'a tarefa que faltava enviar sobe, uma vez' (SobeUmaVez 'tasks' 'Presa na troca'); Confere 'e a de antes continua lá' ((Quantas 'tasks' 'Criada na 1.6.0') -eq 1)

Write-Host '== o que o instalador da troca entrega ao Windows'
& { $Msi = $Troca; $v1 = '2.0.0'; $codigoCerto = '11'; $aMaisNoContrato = 'programa java-options=-Dmv.troca=1'; try { . (Join-Path (Split-Path $PSScriptRoot) 'contrato-windows.ps1') } catch { Confere 'o contrato do instalador foi lido' $false $_ } }

Write-Host '== todas as áreas, no lugar do de sempre'
Tecla '^1'; Tecla '^n'; Tecla 'oi depois da troca'; Tecla '{ENTER}'; Confere 'conversa' (Chegou 'oi depois da troca'); Start-Sleep 5; Foto 'troca-conversa'
[void](Invoke-RestMethod "$BASE/teste/agenda?v=1" -Method Post); Tecla '^r'; Start-Sleep 4; Tecla '^2'; Start-Sleep 4; Foto 'troca-agenda'
Tecla '^3'; Start-Sleep 3; Foto 'troca-financas'; Clicar 459 33; Start-Sleep 1; Foto 'troca-futuro'; Clicar 517 33; Start-Sleep 1; Foto 'troca-vr'; Clicar 780 768; Tecla '32 no almoco'; Tecla '{ENTER}'; Confere 'gasto no VR chega ao servidor' (Tem 'vr' { $_.valor -eq 32 }); Tecla '{ESC}'
Tecla '^4'; Start-Sleep 2; Foto 'troca-notas'; Tecla 'n'; Start-Sleep 1; Tecla 'Nota depois da troca'; Tecla '{ENTER}'; Tecla 'escrita no app novo'; Confere 'nota nova chega ao servidor' (SobeUmaVez 'notes' 'Nota depois da troca'); Tecla '{ESC}'; Confere 'e a nota antiga continua igual' (Tem 'notes' { $_.id -eq 'nvelha' -and $_.body -eq 'fica igual' })
Tecla '^5'; Start-Sleep 2; Foto 'troca-agentes'; $era = Ajuste 'memory.write_approval'; Buscar 'pedir ok para lembrar'; Tecla '{ENTER}'; Confere 'o Controle muda um ajuste no servidor' (Vale 'memory.write_approval' (-not $era)); Tecla '{ESC}'; Tecla '^z'; Confere 'e desfaz' (Vale 'memory.write_approval' $era); Tecla '^6'; Start-Sleep 3; Foto 'troca-controle'
Confere 'o teto da conta (4.100) ficou como estava, sem o de partida por cima' ((Ajustados) -eq $guardado) (Ajustados)
$bloco = Start-Process notepad -PassThru; Start-Sleep 3; try { [void][Tela]::SetForegroundWindow($bloco.MainWindowHandle) } catch {}; $antes = Decisoes; [void](PedirAgente 'trabalho aprovar um'); Confere 'o pedido aparece como aviso do Minha Vida' ([bool](Pedido)); Foto 'troca-aviso'; Apertar 'Aprovar'; Confere 'aprovar pelo aviso chega ao Hermes' ([bool](Espera { (Decisoes) -eq "$antes once".Trim() } 20)) (Decisoes); Stop-Process -Id $bloco.Id -Force -ErrorAction SilentlyContinue
Confere 'cada programa com o seu endereço de aviso' ((Endereco 'app.minhavida.pc').StartsWith("`"$PROGRAMA`" ")) (Endereco 'app.minhavida.pc'); [void][Tela]::SetForegroundWindow((Janela).MainWindowHandle); Fechar; SemErros 'depois da troca'

Write-Host '== conta sem teto guardado: só abrir não grava o de partida'
Abrir; Cena 'sem-vr'; Tecla '^3'; Start-Sleep 4; Foto 'sem-teto'; Clicar 459 33; Start-Sleep 2; Clicar 517 33; Start-Sleep 2; Foto 'sem-vr'; Tecla '^r'; Start-Sleep 4; Fechar; Confere 'nem teto nem VR foram gravados sozinhos' (@((Docs).docs.ajustes.items).Count -eq 0 -and @((Docs).docs.vr.items).Count -eq 0) "$(Ajustados)"

Write-Host '== entrar do zero no app da troca'
$aLado = "$DADOS-guardado"; [void](Espera { Move-Item $DADOS $aLado -ErrorAction Stop; $true } 20); $sessaoNova = Join-Path $DADOS 'dados\sessao.properties'; Entrar 'troca'; Foto 'troca-do-zero'; Fechar; [void](Espera { Remove-Item $DADOS -Recurse -Force -ErrorAction Stop; $true } 20); Move-Item $aLado $DADOS
Abrir; Cena 'teto=4100'; Confere 'de volta à conta de antes, sem entrar' ((Conta) -eq $conta0)

Write-Host '== a volta, pelo botão do app novo'
Publicar $Volta 12 '2.0.1' -estragado; Tecla '^,'; Start-Sleep 4; Foto 'troca-ajustes'; Clicar 744 672; Start-Sleep 20; Foto 'troca-arquivo-errado'; Confere 'recusa um instalador trocado e continua aberto' ((Instalado).DisplayVersion -eq '2.0.0' -and [bool](Janela)); Fechar
Publicar $Volta 12 '2.0.1'; Abrir; SoOInstalador; Tecla '^4'; Start-Sleep 1; Tecla 'n'; Start-Sleep 1; Tecla 'Presa na volta'; Tecla '{ENTER}'; Tecla 'escrita sem rede'; Start-Sleep 2; Tecla '{ESC}'
Tecla '^,'; Start-Sleep 4; Foto 'troca-ajustes-certo'; Clicar 744 672; Start-Sleep 2; Foto 'voltando'; Virou '2.0.0' '2.0.1' 12; Foto 'volta-sem-rede'
Confere 'a volta abre na mesma conta' ((Conta) -eq $conta0); Confere 'e é o programa de sempre' (-not ((Cfg) -match 'mv\.troca')); Confere 'com os dados que estavam no computador' ((Get-Content (Join-Path $DADOS 'dados\marca-da-prova.txt')) -eq 'fica'); DeTesteIgual 'depois da volta'
RedeDeVolta; Confere 'a nota que faltava enviar sobe, uma vez' (SobeUmaVez 'notes' 'Presa na volta'); Clicar 760 600; Tecla '^4'; Start-Sleep 1; Clicar 444 142; Tecla 'Depois da volta'; Tecla '{ENTER}'; Confere 'e grava normalmente' (SobeUmaVez 'tasks' 'Depois da volta'); Foto 'volta-tarefas'; Tecla '^5'; Start-Sleep 2; Foto 'volta-notas'
Confere 'nada se perdeu nem repetiu' (-not (@('tasks', 'Criada na 1.6.0'), @('tasks', 'Presa na troca'), @('notes', 'Nota de antes da troca'), @('notes', 'Nota depois da troca') | Where-Object { (Quantas $_[0] $_[1]) -ne 1 })); Confere 'o teto e o VR da conta continuam guardados' ((Ajustados) -eq $guardado -and (Tem 'vr' { $_.id -eq 'ajustes' -and $_.valor -eq 1800 })) (Ajustados)
Tecla '^,'; Start-Sleep 3; Foto 'volta-ajustes'; Fechar; SemErros 'depois da volta'

Write-Host '== o de teste sai sem levar o outro'
Trocar $deTeste; [void][Tela]::ShowWindow((Janela).MainWindowHandle, 9); Arrumar; Tecla '^n'; Tecla 'o de teste segue vivo'; Tecla '{ENTER}'; Confere 'o de teste ainda conversa' (Chegou 'o de teste segue vivo'); Foto 'de-teste-no-fim'; Fechar; SemErros 'no de teste'; Trocar $deSempre
$u = Start-Process msiexec -ArgumentList '/x', (Instalado 'Minha Vida Novo').PSChildName, '/qn', '/norestart' -Wait -PassThru; Confere 'e sai sem levar o outro' ($u.ExitCode -eq 0 -and -not (Test-Path $deTeste.PROGRAMA) -and (Test-Path $PROGRAMA) -and (Test-Path $menu[0].FullName) -and (Test-Path $mesa[0].FullName) -and @(Instalado).Count -eq 1)
