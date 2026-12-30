# O app inteiro, área por área: conversa, busca, Controle, sem rede, Agenda, Notas, Finanças e VR, lado a lado, reabrir e tela larga. Cada passo é conferido no servidor de demonstração.
# As peças vêm de prova-windows.ps1; os dados de Finanças, de novo-cena.mjs. O mesmo percurso no Linux: novo.pc.sh e novo_inteiro.pc.sh. Os cliques são em pontos da janela de 1366x820.
Set-TimeZone -Id 'E. South America Standard Time' # o fuso dele: a Agenda e o VR contam os dias daqui
Write-Host '== conversar'
Tecla 'oi do Windows'; Tecla '{ENTER}'; Confere 'a primeira mensagem chega ao Hermes' (Chegou 'oi do Windows'); Start-Sleep 5; Foto 'conversa'
Tecla '^n'; Tecla 'segunda conversa'; Tecla '{ENTER}'; Confere 'Ctrl N começa outra' (Chegou 'segunda conversa'); Start-Sleep 5
Write-Host '== busca, com o mouse parado no meio'
$p = New-Object Tela+P; $p.x = 683; $p.y = 492; [void][Tela]::ClientToScreen((Janela).MainWindowHandle, [ref]$p); [void][Tela]::SetCursorPos($p.x, $p.y)
Buscar 'pedir ok para lembrar'; Foto 'busca'; Tecla '{ENTER}'; Confere 'a busca acha o ajuste e o Enter liga, no servidor' (Vale 'memory.write_approval' $true); Tecla '{ESC}'; Tecla '^z'; Confere 'Ctrl Z desfaz, no servidor' (Vale 'memory.write_approval' $false)

Write-Host '== Controle'
Buscar 'controle'; Tecla '{ENTER}'; Start-Sleep 3; Foto 'controle'; $limite = Ajuste 'app.max_agentes'; Clicar 793 667; Confere 'o contador grava no servidor' (Vale 'app.max_agentes' ($limite + 1)) (Ajuste 'app.max_agentes'); Tecla '^z'; Confere 'e volta ao que era' (Vale 'app.max_agentes' $limite) (Ajuste 'app.max_agentes')
foreach ($t in @('modelos', 192), @('permissoes', 250), @('ferramentas', 294), @('memoria', 440), @('agendadas', 542), @('saude', 600), @('historico', 644), @('avancado', 688)) { Clicar 170 $t[1]; Start-Sleep 1; Foto "controle-$($t[0])" }

Write-Host '== sem rede'
[void](Invoke-RestMethod "$BASE/teste/cair?ms=20000" -Method Post); Buscar 'pedir ok para lembrar'; Tecla '{ENTER}'; Start-Sleep 3; Foto 'sem-rede'; Tecla '{ESC}'; [void](Invoke-RestMethod "$BASE/teste/cair?ms=0" -Method Post)
Confere 'sem rede nada muda no servidor' (-not (Ajuste 'memory.write_approval')); Buscar 'pedir ok para lembrar'; Tecla '{ENTER}'; Confere 'com a rede de volta, muda' (Vale 'memory.write_approval' $true); Tecla '{ESC}'; Tecla '^z'; [void](Vale 'memory.write_approval' $false)

Write-Host '== Agenda'
Cena 'sem-vr'; Tecla '^2'; Start-Sleep 4; Foto 'agenda'; Clicar 780 768; Tecla 'dentista novo amanha 15h'; Start-Sleep 1; Foto 'agenda-previa'; Tecla '{ENTER}'
Confere 'o que ele escreve vira compromisso no Google, na hora certa' ([bool](Espera { [Text.Encoding]::UTF8.GetString((Invoke-WebRequest "$BASE/teste/google" -Method Post).RawContentStream.ToArray()) -match '"Dentista novo","start":\{"dateTime":"[^"]*T15:00:00' } 20)); Tecla '{ESC}'
Clicar 1012 49; Foto 'agenda-mes'; Clicar 874 49; Foto 'agenda-dia'; Clicar 941 49; Foto 'agenda-semana'

Write-Host '== Notas'
Tecla '^4'; Start-Sleep 2; Foto 'notas'; Tecla 'n'; Start-Sleep 1; Tecla 'Nota no Windows'; Tecla '{ENTER}'; Tecla '- um'; Tecla '{ENTER}'; Tecla 'dois'
Confere 'nota nova, com a lista, chega ao servidor' (Tem 'notes' { $_.title -eq 'Nota no Windows' -and $_.body -eq "- um`n- dois" }); Foto 'nota'; Tecla '{ESC}'

Write-Host '== Finanças e VR'
Tecla '^3'; Start-Sleep 2; Foto 'financas'; Clicar 780 768; Tecla 'uber 23,40'; Tecla '{ENTER}'; Confere 'o gasto escrito na caixa chega ao servidor, na categoria' (Tem 'tx' { $_.amount -eq 23.4 -and $_.cat -eq 'Transporte' }); Foto 'gasto'; Tecla '{ESC}'
Clicar 459 33; Start-Sleep 1; Foto 'futuro'; Clicar 517 33; Start-Sleep 1; Foto 'vr-pergunta'; Clicar 575 191; Clicar 683 279; Tecla '1500'; Foto 'vr-valor'; Clicar 683 573
Confere 'o VR pergunta quanto e quando cai, e guarda' (Tem 'vr' { $_.id -eq 'ajustes' -and $_.valor -eq 1500 -and $_.recarga -eq 'util' }); Foto 'vr-guardado'; Clicar 780 768; Tecla '32 no almoco'; Tecla '{ENTER}'; Confere 'gasto no VR chega ao servidor' (Tem 'vr' { $_.valor -eq 32 }); Tecla '{ESC}'
Cena; Foto 'vr'; Tecla '^5'; Start-Sleep 2; Foto 'agentes'; Fechar; SemErros 'nas áreas novas'; Abrir; Tecla '^4'; Start-Sleep 2; Foto 'notas-reaberto'

Write-Host '== lado a lado'
Tecla '^1'; Tecla '^k'; Tecla 'segunda'; Tecla '{ENTER}'; Start-Sleep 2
Clicar 1286 28; Start-Sleep 1; Foto 'menu-ao-lado'; Tecla '{DOWN}'; Tecla '{ENTER}'; Start-Sleep 2; Confere 'outra conversa ao lado' ([bool](Espera { @((Pref 'novo.pc.mesa' | ConvertFrom-Json).colunas).Count -eq 2 } 15)) (Pref 'novo.pc.mesa')
Tecla 'da coluna nova'; Tecla '{ENTER}'; Confere 'o que ele escreve vai para a coluna em uso' (Chegou 'da coluna nova'); Start-Sleep 5; Foto 'lado-a-lado'

Write-Host '== reabrir'
$antes = Pref 'novo.pc.mesa'; Fechar; SemErros 'conversando'; Abrir; Confere 'reabre com as mesmas colunas' ((Pref 'novo.pc.mesa') -eq $antes) "$antes / $(Pref 'novo.pc.mesa')"; Confere 'e sem entrar de novo' (Select-String -Quiet '^t=dpapi' $sessao); Foto 'reaberto'

Write-Host '== menu e ajustes'
Tecla '^k'; Tecla 'segunda'; Tecla '{ENTER}'; Start-Sleep 2; Foto 'menu-aberto'; Tecla '^b'; Start-Sleep 1; Foto 'menu-recolhido'; Tecla '^b'; Start-Sleep 1; Tecla '^,'; Start-Sleep 2; Foto 'ajustes'; Fechar; SemErros 'usando'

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
Abrir
