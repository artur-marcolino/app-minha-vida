# O app novo num Windows de verdade: instala AO LADO do de sempre, abre, entra, conversa, busca, Controle, menu, sem rede, reabre, avisa, tela larga e desinstala sem tocar no outro.
# Com -Anterior (o último instalador entregue), instala ele primeiro, entra, conversa e põe o de agora por cima: a conta e as conversas têm de continuar.
# As peças vêm de prova-windows.ps1; o instalador vem em -Lado (gradlew :desktop:packageMsi -Pmv.novo=1). Os dados de Finanças vêm de novo-cena.mjs. O mesmo percurso no Linux: novo.pc.sh. Os cliques são em pontos da janela de 1366x820.
if (-not $Lado) { Write-Host '       sem -Lado: o app novo não foi provado'; return }
$deSempre = @{ NOME = $NOME; PROGRAMA = $PROGRAMA; DADOS = $DADOS; ESQUEMA = $ESQUEMA }; $latin1 = [Text.Encoding]::GetEncoding(28591)
function Trocar($a) { foreach ($k in $a.Keys) { Set-Variable -Scope Script -Name $k -Value $a[$k] } }
function Pref($k) { [regex]::Match([IO.File]::ReadAllText((Join-Path $DADOS 'dados\prefs.properties'), $latin1), "(?m)^$([regex]::Escape($k))=(.*?)\r?$").Groups[1].Value -replace '\\(.)', '$1' }
function Chegou($t) { [bool](Espera { (Invoke-RestMethod "$BASE/teste/hermes" -Method Post | ConvertTo-Json -Depth 20 -Compress) -match $t } 20) }
function Ajuste($id) { (Api GET "/api/controle/ajuste/$id").ajuste.valor }
function Vale($id, $v) { [bool](Espera { (Ajuste $id) -eq $v } 15) }
function Buscar($t) { Tecla '^k'; Tecla $t; Start-Sleep 1 }
function SemErros($quando) { $r = Get-Content (Join-Path $DADOS 'cache\registro.txt') -ErrorAction SilentlyContinue; Confere "sem erros no registro, $quando" (-not ($r -match '^E/|Exception')) (($r -match '^E/|Exception') -join ' ; ') }
function Endereco($q) { $x = Get-Item "HKCU:\Software\Classes\$q\shell\open\command" -ErrorAction SilentlyContinue; if ($x) { [string]$x.GetValue('') } else { '' } }
function Cena { node "$PSScriptRoot\novo-cena.mjs" $BASE @args | Write-Host; Confere 'dados de exemplo no servidor' ($LASTEXITCODE -eq 0); [void](Invoke-RestMethod "$BASE/teste/agenda?v=1" -Method Post); Tecla '^r'; Start-Sleep 4 }
function Tem($modulo, [scriptblock]$qual) { [bool](Espera { (Docs).docs.$modulo.items | Where-Object $qual } 20) }
function Instalar($msi, $nome) { $i = Start-Process msiexec -ArgumentList '/i', "`"$msi`"", '/qn', '/norestart', '/l*v', "`"$Fotos\instalar-$nome.log`"" -Wait -PassThru; Confere "o instalador ($nome) termina sem erro" ($i.ExitCode -eq 0) "código $($i.ExitCode)" }
function Entrar($fase) {
  Abrir; Foto "$fase-entrar"; Clicar 683 409; $entrou = Espera { (Test-Path $sessaoNova) -and (Select-String -Quiet '^t=dpapi' $sessaoNova) } 45; Start-Sleep 3; Foto "$fase-depois-do-navegador"
  Confere 'login: navegador abre, volta e o novo entra, com a sessão cifrada' ([bool]$entrou); Confere 'e a janela vem para a frente' (NaFrente); Get-Process msedge, chrome, firefox -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue; Start-Sleep 1
  if (-not $entrou) { Arrumar; Clicar 683 520; Start-Sleep 4 }; Arrumar
}
function Menu($a, $b) { Join-Path $env:APPDATA "Microsoft\Windows\Start Menu\Programs\$a\$b.lnk" }

Set-TimeZone -Id 'E. South America Standard Time' # o fuso dele: a Agenda e o VR contam os dias daqui
Write-Host '== o de sempre, antes de o novo chegar'
[void](PedirAgente 'trabalho de contas chamado primeiro'); $nota0 = Start-Process notepad -PassThru; Start-Sleep 2; try { [void][Tela]::SetForegroundWindow($nota0.MainWindowHandle) } catch {}
Confere 'o de sempre avisa' ([bool](Espera { (Historico) -match 'Primeiro' } 60)); Stop-Process -Id $nota0.Id -Force -ErrorAction SilentlyContinue; Fechar
$exe0 = (Get-FileHash $PROGRAMA).Hash; $sessao0 = (Select-String '^t=' (Join-Path $DADOS 'dados\sessao.properties')).Line; $chave0 = Endereco 'app.minhavida.pc'; $v0 = (Instalado).DisplayVersion

$doNovo = @{ NOME = 'Minha Vida Novo'; PROGRAMA = (Join-Path $env:LOCALAPPDATA 'Minha Vida Novo\Minha Vida Novo.exe'); DADOS = (Join-Path $env:LOCALAPPDATA 'Minha Vida Dados-novo-teste'); ESQUEMA = 'app.minhavida.pc.novo' }
$sessaoNova = Join-Path $doNovo.DADOS 'dados\sessao.properties'
if ($Anterior) {
  Write-Host '== o Minha Vida Novo que ele já tem, com a conta e uma conversa'
  Instalar $Anterior 'anterior'; Trocar $doNovo; $vAntes = (Instalado $NOME).DisplayVersion; Entrar 'anterior'
  Tecla 'antes de atualizar'; Tecla '{ENTER}'; Confere 'conversa no anterior' (Chegou 'antes de atualizar'); Start-Sleep 5; Clicar 1286 28; Tecla '{DOWN}'; Tecla '{ENTER}'; Start-Sleep 2; Foto 'anterior-conversa'; Fechar; $tAntes = (Select-String '^t=' $sessaoNova).Line; $mesaAntes = Pref 'novo.pc.mesa'
  Write-Host '== o de agora por cima'
  Instalar $Lado 'por-cima'; $vAgora = (Instalado $NOME).DisplayVersion; Confere "a versão sobe ($vAntes para $vAgora) e fica um só" (@(Instalado $NOME).Count -eq 1 -and [version]$vAgora -gt [version]$vAntes)
  $cfg = Get-Content (Join-Path (Split-Path $PROGRAMA) 'app\Minha Vida Novo.cfg') -Raw; Confere 'o programa instalado é o de agora' ($cfg -match 'mv\.versao=2\.0\.0-teste\.(\d+)' -and [int]$Matches[1] -eq ([version]$vAgora).Build) $Matches[0]
  Abrir; Foto 'por-cima-aberto'; Confere 'continua na conta, sem entrar de novo' ((Select-String '^t=' $sessaoNova).Line -eq $tAntes); Confere 'com as mesmas colunas' ($mesaAntes -and (Pref 'novo.pc.mesa') -eq $mesaAntes) "$mesaAntes / $(Pref 'novo.pc.mesa')"
  Tecla '^n'; Tecla 'depois de atualizar'; Tecla '{ENTER}'; Confere 'e conversa pela conta de antes' (Chegou 'depois de atualizar'); Start-Sleep 4; Foto 'por-cima-conversa'; Tecla '^3'; Start-Sleep 2; Foto 'por-cima-financas'; Fechar; SemErros 'depois de atualizar'
  Remove-Item $DADOS -Recurse -Force # daqui em diante, como quem instala pela primeira vez
} else { Write-Host '== instalar o novo ao lado'; Instalar $Lado 'novo'; Trocar $doNovo }
Confere 'o programa novo está no lugar dele' (Test-Path $PROGRAMA); Confere 'aparecem os dois em Aplicativos instalados' (@(Instalado).Count -eq 1 -and @(Instalado 'Minha Vida Novo').Count -eq 1); Write-Host "       o de sempre $v0, o novo $((Instalado 'Minha Vida Novo').DisplayVersion)"
Confere 'o de sempre continua igual' ((Test-Path $deSempre.PROGRAMA) -and (Get-FileHash $deSempre.PROGRAMA).Hash -eq $exe0 -and (Instalado).DisplayVersion -eq $v0)
$atalho = Menu 'Minha Vida Novo' 'Minha Vida Novo'; $mesaNova = Join-Path ([Environment]::GetFolderPath('Desktop')) 'Minha Vida Novo.lnk'; Confere 'atalhos do novo no menu Iniciar e na área de trabalho' ((Test-Path $atalho) -and (Test-Path $mesaNova)); Confere 'e os do de sempre continuam' ((Test-Path $menu[0].FullName) -and (Test-Path $mesa[0].FullName))
if (-not (Test-Path $PROGRAMA)) { Trocar $deSempre; return }

Write-Host '== abrir o novo pelo atalho (servidor de verdade, sem entrar)'
Remove-Item Env:MV_TESTE; Start-Process $atalho; Confere 'abre pelo atalho, com o próprio nome' ([bool](Espera { Janela } 60)); Start-Sleep 6; if (Janela) { Arrumar }; Foto 'novo-pelo-atalho'; Fechar; $env:MV_TESTE = $BASE
$semTeste = Join-Path $env:LOCALAPPDATA 'Minha Vida Dados-novo'; Confere 'com os dados numa pasta só dele' (Test-Path $semTeste)

Write-Host '== do zero, várias vezes: a janela abre e fica'
foreach ($vez in 1..4) { Remove-Item $DADOS -Recurse -Force -ErrorAction SilentlyContinue; Abrir; Fechar }; Remove-Item $DADOS -Recurse -Force -ErrorAction SilentlyContinue

Write-Host '== entrar'
Entrar 'novo'; Foto 'novo-dentro'

Write-Host '== conversar'
Tecla 'oi do programa novo'; Tecla '{ENTER}'; Confere 'a primeira mensagem chega ao Hermes' (Chegou 'oi do programa novo'); Start-Sleep 5; Foto 'novo-conversa'
Tecla '^n'; Tecla 'segunda conversa'; Tecla '{ENTER}'; Confere 'Ctrl N começa outra' (Chegou 'segunda conversa'); Start-Sleep 5
Write-Host '== busca, com o mouse parado no meio'
$p = New-Object Tela+P; $p.x = 683; $p.y = 492; [void][Tela]::ClientToScreen((Janela).MainWindowHandle, [ref]$p); [void][Tela]::SetCursorPos($p.x, $p.y)
Buscar 'pedir ok para lembrar'; Foto 'novo-busca'; Tecla '{ENTER}'; Confere 'a busca acha o ajuste e o Enter liga, no servidor' (Vale 'memory.write_approval' $true); Tecla '{ESC}'; Tecla '^z'; Confere 'Ctrl Z desfaz, no servidor' (Vale 'memory.write_approval' $false)

Write-Host '== Controle'
Buscar 'controle'; Tecla '{ENTER}'; Start-Sleep 3; Foto 'novo-controle'; $limite = Ajuste 'app.max_agentes'; Clicar 793 667; Confere 'o contador grava no servidor' (Vale 'app.max_agentes' ($limite + 1)) (Ajuste 'app.max_agentes'); Tecla '^z'; Confere 'e volta ao que era' (Vale 'app.max_agentes' $limite) (Ajuste 'app.max_agentes')
foreach ($t in @('modelos', 192), @('permissoes', 250), @('ferramentas', 294), @('memoria', 440), @('agendadas', 542), @('saude', 600), @('historico', 644), @('avancado', 688)) { Clicar 170 $t[1]; Start-Sleep 1; Foto "novo-controle-$($t[0])" }

Write-Host '== sem rede'
[void](Invoke-RestMethod "$BASE/teste/cair?ms=20000" -Method Post); Buscar 'pedir ok para lembrar'; Tecla '{ENTER}'; Start-Sleep 3; Foto 'novo-sem-rede'; Tecla '{ESC}'; [void](Invoke-RestMethod "$BASE/teste/cair?ms=0" -Method Post)
Confere 'sem rede nada muda no servidor' (-not (Ajuste 'memory.write_approval')); Buscar 'pedir ok para lembrar'; Tecla '{ENTER}'; Confere 'com a rede de volta, muda' (Vale 'memory.write_approval' $true); Tecla '{ESC}'; Tecla '^z'; [void](Vale 'memory.write_approval' $false)

Write-Host '== Agenda'
Cena 'sem-vr'; Tecla '^2'; Start-Sleep 4; Foto 'novo-agenda'; Clicar 780 768; Tecla 'dentista novo amanha 15h'; Start-Sleep 1; Foto 'novo-agenda-previa'; Tecla '{ENTER}'
Confere 'o que ele escreve vira compromisso no Google, na hora certa' ([bool](Espera { [Text.Encoding]::UTF8.GetString((Invoke-WebRequest "$BASE/teste/google" -Method Post).RawContentStream.ToArray()) -match '"Dentista novo","start":\{"dateTime":"[^"]*T15:00:00' } 20)); Tecla '{ESC}'
Clicar 1012 49; Foto 'novo-agenda-mes'; Clicar 874 49; Foto 'novo-agenda-dia'; Clicar 941 49; Foto 'novo-agenda-semana'

Write-Host '== Notas'
Tecla '^4'; Start-Sleep 2; Foto 'novo-notas'; Tecla 'n'; Start-Sleep 1; Tecla 'Nota no Windows'; Tecla '{ENTER}'; Tecla '- um'; Tecla '{ENTER}'; Tecla 'dois'
Confere 'nota nova, com a lista, chega ao servidor' (Tem 'notes' { $_.title -eq 'Nota no Windows' -and $_.body -eq "- um`n- dois" }); Foto 'novo-nota'; Tecla '{ESC}'

Write-Host '== Finanças e VR'
Tecla '^3'; Start-Sleep 2; Foto 'novo-financas'; Clicar 780 768; Tecla 'uber 23,40'; Tecla '{ENTER}'; Confere 'o gasto escrito na caixa chega ao servidor, na categoria' (Tem 'tx' { $_.amount -eq 23.4 -and $_.cat -eq 'Transporte' }); Foto 'novo-gasto'; Tecla '{ESC}'
Clicar 459 33; Start-Sleep 1; Foto 'novo-futuro'; Clicar 517 33; Start-Sleep 1; Foto 'novo-vr-pergunta'; Clicar 575 191; Clicar 683 279; Tecla '1500'; Foto 'novo-vr-valor'; Clicar 683 573
Confere 'o VR pergunta quanto e quando cai, e guarda' (Tem 'vr' { $_.id -eq 'ajustes' -and $_.valor -eq 1500 -and $_.recarga -eq 'util' }); Foto 'novo-vr-guardado'; Clicar 780 768; Tecla '32 no almoco'; Tecla '{ENTER}'; Confere 'gasto no VR chega ao servidor' (Tem 'vr' { $_.valor -eq 32 }); Tecla '{ESC}'
Cena; Foto 'novo-vr'; Tecla '^5'; Start-Sleep 2; Foto 'novo-agentes'; Fechar; SemErros 'nas áreas novas'; Abrir; Tecla '^4'; Start-Sleep 2; Foto 'novo-notas-reaberto'

Write-Host '== lado a lado'
Tecla '^1'; Tecla '^k'; Tecla 'segunda'; Tecla '{ENTER}'; Start-Sleep 2
Clicar 1286 28; Start-Sleep 1; Foto 'novo-menu-ao-lado'; Tecla '{DOWN}'; Tecla '{ENTER}'; Start-Sleep 2; Confere 'outra conversa ao lado' ([bool](Espera { @((Pref 'novo.pc.mesa' | ConvertFrom-Json).colunas).Count -eq 2 } 15)) (Pref 'novo.pc.mesa')
Tecla 'da coluna nova'; Tecla '{ENTER}'; Confere 'o que ele escreve vai para a coluna em uso' (Chegou 'da coluna nova'); Start-Sleep 5; Foto 'novo-lado-a-lado'

Write-Host '== reabrir'
$antes = Pref 'novo.pc.mesa'; Fechar; SemErros 'conversando'; Abrir; Confere 'reabre com as mesmas colunas' ((Pref 'novo.pc.mesa') -eq $antes) "$antes / $(Pref 'novo.pc.mesa')"; Confere 'e sem entrar de novo' (Select-String -Quiet '^t=dpapi' $sessaoNova); Foto 'novo-reaberto'

Write-Host '== menu, ajustes e avisos'
Tecla '^k'; Tecla 'segunda'; Tecla '{ENTER}'; Start-Sleep 2; Foto 'novo-menu-aberto'; Tecla '^b'; Start-Sleep 1; Foto 'novo-menu-recolhido'; Tecla '^b'; Start-Sleep 1
Tecla '^,'; Start-Sleep 2; Foto 'novo-ajustes'; Clicar 1284 386; Confere 'nasce sem avisar, e a chave liga' ([bool](Espera { (Pref 'avisos') -eq 'true' } 8)) (Pref 'avisos')
$nota = Start-Process notepad -PassThru; Start-Sleep 3; try { [void][Tela]::SetForegroundWindow($nota.MainWindowHandle) } catch {}; $antes = Decisoes
[void](PedirAgente 'trabalho aprovar um'); Confere 'o pedido aparece como aviso do novo' ([bool](Pedido)); Foto 'novo-aviso'; Apertar 'Aprovar'; Confere 'aprovar pelo aviso chega ao Hermes' ([bool](Espera { (Decisoes) -eq "$antes once".Trim() } 20)) (Decisoes); Stop-Process -Id $nota.Id -Force -ErrorAction SilentlyContinue
$k = 'HKCU:\Software\Classes'; Confere 'cada um com o seu endereço de aviso' ($chave0 -and (Endereco 'app.minhavida.pc') -eq $chave0 -and (Endereco 'app.minhavida.pc.novo').StartsWith("`"$PROGRAMA`" ")) "$(Endereco 'app.minhavida.pc') / $(Endereco 'app.minhavida.pc.novo')"; Confere 'e o seu nome' ((Get-ItemProperty "$k\AppUserModelId\app.minhavida.pc.novo" -ErrorAction SilentlyContinue).DisplayName -eq 'Minha Vida Novo' -and (Get-ItemProperty "$k\AppUserModelId\app.minhavida.pc" -ErrorAction SilentlyContinue).DisplayName -eq 'Minha Vida')
[void][Tela]::SetForegroundWindow((Janela).MainWindowHandle); Fechar; SemErros 'usando'

Write-Host '== tela larga'
foreach ($r in @(3440, 1440), @(2560, 1440), @(2560, 1080), @(1920, 1080)) { powershell.exe -NoProfile -Command "Set-DisplayResolution -Width $($r[0]) -Height $($r[1]) -Force" 2>$null | Out-Null; Start-Sleep 2; if ([Tela]::GetSystemMetrics(0) -eq $r[0]) { break } }
$larg = [Tela]::GetSystemMetrics(0); Write-Host "       tela de $larg x $([Tela]::GetSystemMetrics(1))"; Confere 'a tela da prova tem pelo menos 1920' ($larg -ge 1920) $larg
# esta máquina não chega à largura do monitor dele: o segundo passe pede ao programa uma escala menor, e a janela maximizada passa a ter 3440 pontos
foreach ($pontos in @($larg, 3440 | Select-Object -Unique)) {
  if ($pontos -ne $larg) { $env:JAVA_TOOL_OPTIONS = '-Dsun.java2d.uiScale=' + ($larg / $pontos).ToString('0.0000', [cultureinfo]::InvariantCulture) }
  Start-Process $PROGRAMA; $j = Espera { Janela } 60; Start-Sleep 5; if (-not $j) { Confere "abre com $pontos pontos" $false; break }; [void][Tela]::ShowWindow($j.MainWindowHandle, 3); [void][Tela]::SetForegroundWindow($j.MainWindowHandle); Start-Sleep 3; Confere "maximiza com $pontos pontos" ([Tela]::IsZoomed((Janela).MainWindowHandle)); Foto "larga-$pontos-conversa"
  Tecla '^b'; Start-Sleep 1; Foto "larga-$pontos-menu"; Tecla '^b'; Start-Sleep 1; Tecla '^k'; Start-Sleep 1; Foto "larga-$pontos-busca-vazia"; Tecla 'pedir ok para lembrar'; Start-Sleep 1; Foto "larga-$pontos-busca"
  $era = Ajuste 'memory.write_approval'; Tecla '{ENTER}'; Confere "a busca funciona com $pontos pontos" (Vale 'memory.write_approval' (-not $era)); Tecla '{ESC}'; Tecla '^z'; [void](Vale 'memory.write_approval' $era); Start-Sleep 1
  Buscar 'controle'; Tecla '{ENTER}'; Start-Sleep 3; Foto "larga-$pontos-controle"
  foreach ($a in @('2', 'agenda'), @('3', 'financas'), @('4', 'notas')) { Tecla "^$($a[0])"; Start-Sleep 3; Foto "larga-$pontos-$($a[1])" }; Remove-Item Env:JAVA_TOOL_OPTIONS -ErrorAction SilentlyContinue; Fechar; SemErros "com $pontos pontos"
}
powershell.exe -NoProfile -Command 'Set-DisplayResolution -Width 1600 -Height 900 -Force' | Out-Null; Start-Sleep 2

Write-Host '== os dois abertos, e o novo sai sem levar o outro'
Start-Process $PROGRAMA; $doNovo = Espera { Janela } 60; Trocar $deSempre; Start-Process $PROGRAMA; $doVelho = Espera { Janela } 60; Start-Sleep 5; Confere 'os dois abrem ao mesmo tempo' ([bool]$doNovo -and [bool]$doVelho); if (Janela) { Arrumar }; Tecla '^4'; Start-Sleep 2; Foto 'os-dois-abertos'
Confere 'o de sempre continua na conta, com o mesmo login' ((Select-String '^t=' (Join-Path $DADOS 'dados\sessao.properties')).Line -eq $sessao0); Trocar @{ NOME = 'Minha Vida Novo' }; Fechar; Trocar $deSempre
$u = Start-Process msiexec -ArgumentList '/x', (Instalado 'Minha Vida Novo').PSChildName, '/qn', '/norestart' -Wait -PassThru; Confere 'o novo desinstala sem erro' ($u.ExitCode -eq 0) "código $($u.ExitCode)"
Confere 'e leva só o dele' (-not (Test-Path (Join-Path $env:LOCALAPPDATA 'Minha Vida Novo\Minha Vida Novo.exe')) -and -not (Test-Path $atalho) -and -not (Test-Path $mesaNova) -and (Test-Path $menu[0].FullName) -and (Test-Path $mesa[0].FullName) -and (Get-FileHash $PROGRAMA).Hash -eq $exe0 -and @(Instalado).Count -eq 1 -and [bool](Janela))
