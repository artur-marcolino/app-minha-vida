# Prova do app de computador num Windows de verdade (a máquina do GitHub): instala, abre, entra, usa, atualiza e desinstala, com fotos.
#   pwsh ferramentas/prova-windows.ps1 -Msi <instalador> -Novo <instalador mais novo> [-Antigo <instalador já entregue>] -Fotos <pasta>      completa
#        -Parte usar      só instalar, abrir, entrar e os roteiros;  -Parte atualizar      só o usuário comum, atualizar, desinstalar e partir do instalador antigo. As duas metades, juntas, são a completa
#   pwsh ferramentas/prova-windows.ps1 -Rapido -Msi <instalador> -Fotos <pasta>      instala, abre, entra, grava uma tarefa e roda só os roteiros de ferramentas/roteiros/ATUAL
#        -Lado <instalador do app novo, feito com -Pmv.novo=1>      o roteiro "novo" instala este ao lado do de sempre e prova os dois
#        -Anterior <o último instalador do app novo que o dono recebeu>      o mesmo roteiro parte dele e põe o -Lado por cima
#        -Antigo <o publicado hoje> -Troca <2.0.0, com -Pmv.troca=1> -Volta <o de sempre com número maior> -Lado <o de teste>      o roteiro "troca": pelo botão de Ajustes, ida e volta
# O roteiro de uma função é ferramentas/roteiros/<função>.ps1: usa as peças daqui (Confere, Espera, Foto, Clicar, Tecla, Api, ...), com o app aberto e dentro da conta. A completa roda todos.
# Usa só o servidor de demonstração (ferramentas/servidor-teste.mjs). Os cliques são em pontos da janela de 1366x820, a mesma medida de ferramentas/tela-pc.sh.
# NÃO rode no seu computador: ele instala, atualiza e remove o Minha Vida, mexe no mouse e muda a resolução da tela.
param([Parameter(Mandatory)][string]$Msi, [string]$Novo, [string]$Antigo, [string]$Lado, [string]$Anterior, [string]$Troca, [string]$Volta, [switch]$Rapido, [ValidateSet('tudo', 'usar', 'atualizar')][string]$Parte = 'tudo', [Parameter(Mandatory)][string]$Fotos)
$comRoteiros = $Parte -ne 'atualizar'; $comAtualizar = -not $Rapido -and $Parte -ne 'usar'
$ErrorActionPreference = 'Stop'
if (-not $Novo -and (-not $Rapido -or (Select-String -Quiet '^atualizar\s*$' (Join-Path $PSScriptRoot 'roteiros\ATUAL')))) { throw 'Falta -Novo, o instalador para onde atualizar.' }
if (-not $env:GITHUB_ACTIONS) { throw 'Esta prova é só para a máquina do GitHub.' }
Add-Type -AssemblyName System.Windows.Forms, System.Drawing
Add-Type @'
using System; using System.Runtime.InteropServices;
public static class Tela {
  [StructLayout(LayoutKind.Sequential)] public struct R { public int l, t, r, b; }
  [StructLayout(LayoutKind.Sequential)] public struct P { public int x, y; }
  [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
  [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out R r);
  [DllImport("user32.dll")] public static extern bool GetClientRect(IntPtr h, out R r);
  [DllImport("user32.dll")] public static extern bool ClientToScreen(IntPtr h, ref P p);
  [DllImport("user32.dll")] public static extern bool MoveWindow(IntPtr h, int x, int y, int l, int a, bool d);
  [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
  [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int c);
  [DllImport("user32.dll")] public static extern bool IsIconic(IntPtr h);
  [DllImport("user32.dll")] public static extern bool IsZoomed(IntPtr h);
  [DllImport("user32.dll")] public static extern int GetWindowLong(IntPtr h, int i);
  [DllImport("user32.dll")] public static extern IntPtr WindowFromPoint(P p);
  [DllImport("user32.dll")] public static extern IntPtr GetAncestor(IntPtr h, uint f);
  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
  [DllImport("user32.dll")] public static extern int GetSystemMetrics(int i);
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern void mouse_event(uint f, uint x, uint y, uint d, UIntPtr e);
}
'@
[void][Tela]::SetProcessDPIAware()
New-Item -ItemType Directory -Force $Fotos | Out-Null
$RAIZ = Split-Path $PSScriptRoot; $PORTA = 8790; $BASE = "http://127.0.0.1:$PORTA"
$PROGRAMA = Join-Path $env:LOCALAPPDATA 'Minha Vida\Minha Vida.exe'; $DADOS = Join-Path $env:LOCALAPPDATA 'Minha Vida Dados-teste'
$script:falhas = 0; $script:n = 0; $script:NOME = 'Minha Vida'; $script:ESQUEMA = 'app.minhavida.pc' # o roteiro "novo" troca os dois, com $PROGRAMA e $DADOS
$ROTEIROS = Join-Path $PSScriptRoot 'roteiros'; $nomes = if ($Rapido) { @(Get-Content (Join-Path $ROTEIROS 'ATUAL') -ErrorAction SilentlyContinue | ForEach-Object { ($_ -replace '#.*').Trim() } | Where-Object { $_ } | Sort-Object { $_ -eq 'atualizar' }) } else { @(Get-ChildItem $ROTEIROS -Filter *.ps1 | Sort-Object Name | ForEach-Object BaseName | Where-Object { $_ -ne 'atualizar' -and $comRoteiros }) } # atualizar é o último: muda a versão instalada

function Confere($nome, $ok, $detalhe = '') { if ($ok) { Write-Host "OK     $nome" } else { $script:falhas++; Write-Host "FALHA  $nome  $detalhe" } }
function Espera([scriptblock]$f, $s = 30) { $fim = (Get-Date).AddSeconds($s); while ((Get-Date) -lt $fim) { try { $r = & $f; if ($r) { return $r } } catch {}; Start-Sleep -Milliseconds 400 }; return $null }
function TelaToda { [System.Drawing.Rectangle]::new(0, 0, [Tela]::GetSystemMetrics(0), [Tela]::GetSystemMetrics(1)) } # o PrimaryScreen guarda o tamanho de antes quando a resolução muda
function Foto($nome) {
  $script:n++; $b = TelaToda; $i = New-Object System.Drawing.Bitmap $b.Width, $b.Height
  $g = [System.Drawing.Graphics]::FromImage($i); $g.CopyFromScreen($b.Location, [System.Drawing.Point]::Empty, $b.Size); $g.Dispose()
  $i.Save((Join-Path $Fotos ('{0:d2}-{1}.png' -f $script:n, $nome))); $i.Dispose()
}
function Janela { (Get-Process $NOME -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -eq $NOME } | Select-Object -First 1) }
function Arrumar {
  $h = (Janela).MainWindowHandle; $w = New-Object Tela+R; $c = New-Object Tela+R
  [void][Tela]::GetWindowRect($h, [ref]$w); [void][Tela]::GetClientRect($h, [ref]$c)
  [void][Tela]::MoveWindow($h, 0, 0, 1366 + ($w.r - $w.l) - $c.r, 820 + ($w.b - $w.t) - $c.b, $true); [void][Tela]::SetForegroundWindow($h); Start-Sleep 2
}
function Clicar($x, $y) { $p = New-Object Tela+P; $p.x = $x; $p.y = $y; [void][Tela]::ClientToScreen((Janela).MainWindowHandle, [ref]$p); [void][Tela]::SetCursorPos($p.x, $p.y); Start-Sleep -Milliseconds 200; [Tela]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 60; [Tela]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 900 }
function ClicarNaTela($daDireita, $deBaixo) { $b = TelaToda; [void][Tela]::SetCursorPos($b.Width - $daDireita, $b.Height - $deBaixo); Start-Sleep -Milliseconds 300; [Tela]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 60; [Tela]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero) }
function Tecla($t) { [System.Windows.Forms.SendKeys]::SendWait($t); Start-Sleep -Milliseconds 900 }
function SemJanela($foto, $motivo) {
  Foto $foto; Get-Process | Where-Object { $_.MainWindowHandle -ne 0 } | ForEach-Object { Write-Host "       na tela: $($_.ProcessName) «$($_.MainWindowTitle)»" }; Get-Process 'Minha Vida*' -ErrorAction SilentlyContinue | ForEach-Object { Write-Host "       processo: $($_.ProcessName) $($_.Id), desde $($_.StartTime.ToString('HH:mm:ss')), agora $((Get-Date).ToString('HH:mm:ss'))" }
  Registro; Get-WinEvent -FilterHashtable @{ LogName = 'Application'; Level = 1, 2; StartTime = (Get-Date).AddMinutes(-3) } -MaxEvents 3 -ErrorAction SilentlyContinue | ForEach-Object { Write-Host "       Windows: $($_.ProviderName): $(($_.Message -split "`n")[0..3] -join ' ')" }; throw $motivo
}
function Abrir { $b = TelaToda; [void][Tela]::SetCursorPos($b.Width - 3, [int]($b.Height / 2)); Start-Process $PROGRAMA; # mouse fora do caminho: parado no botão de minimizar, a dica do Windows passa por janela do programa
  $j = Espera { Janela } 60; if (-not $j) { SemJanela 'nao-abriu' 'a janela não apareceu' }; Start-Sleep 5; if (-not (Janela)) { SemJanela 'janela-sumiu' 'a janela apareceu e sumiu' }; Arrumar }
function Fechar { $j = Janela; if ($j) { [void]$j.CloseMainWindow(); [void](Espera { -not (Get-Process $NOME -ErrorAction SilentlyContinue) } 20) }; Confere 'fecha pelo X e o processo termina' (-not (Get-Process $NOME -ErrorAction SilentlyContinue)) }
function Registro { Get-ChildItem $env:LOCALAPPDATA -Filter 'Minha Vida*' -Directory | ForEach-Object { $r = Join-Path $_.FullName 'cache\registro.txt'; if (Test-Path $r) { Write-Host "--- $r"; Get-Content $r -TotalCount 60 } } }
function Instalado($nome = 'Minha Vida') { foreach ($k in 'HKCU:\Software', 'HKLM:\Software', 'HKLM:\Software\WOW6432Node') { Get-ChildItem "$k\Microsoft\Windows\CurrentVersion\Uninstall" -ErrorAction SilentlyContinue | ForEach-Object { Get-ItemProperty -LiteralPath $_.PSPath -ErrorAction SilentlyContinue } | Where-Object { $_.PSObject.Properties['DisplayName'] -and $_.DisplayName -eq $nome } } }
function Docs { Invoke-RestMethod "$BASE/api/docs" -Headers @{ Cookie = $script:cookie } }

# avisos: conversa e pedido pela API do servidor de demonstração, botão clicado pela acessibilidade do Windows, no próprio aviso
function Api($m, $u, $b) { $h = @{ Cookie = $script:cookie; Origin = $BASE }; if ($b) { Invoke-RestMethod "$BASE$u" -Method $m -Headers $h -ContentType 'application/json' -Body ($b | ConvertTo-Json) } else { Invoke-RestMethod "$BASE$u" -Method $m -Headers $h } }
function Decisoes { [string](Invoke-RestMethod "$BASE/teste/decisoes" -Method Post) }
function PedirAgente($t) { $c = Api POST '/api/hermes/conversas' @{}; [void](Api POST "/api/hermes/conversas/$($c.id)/enviar" @{ texto = $t; modoDaConversa = $true }); $c.id }
# A acessibilidade do Windows não enxerga os avisos nesta máquina: o de baixo é reconhecido pelos pontos da tela. Cartão liso = mensagem; cartão com dois retângulos claros = pedido com botões.
# Sem isso, uma mensagem que caísse por baixo do pedido levaria o clique no lugar do botão (1 em cada 10 provas).
function AvisoDeBaixo {
  $b = TelaToda; $i = New-Object System.Drawing.Bitmap 400, 1; $g = [System.Drawing.Graphics]::FromImage($i); $g.CopyFromScreen($b.Width - 400, $b.Height - 94, 0, 0, $i.Size); $g.Dispose()
  $c = @{}; foreach ($x in 366, 330, 240, 202, 160, 30) { $c[$x] = $i.GetPixel(400 - $x, 0) }; $i.Dispose()
  if ($c.Values | Where-Object { $_.R -ne $_.G -or $_.G -ne $_.B -or $_.R -lt 200 }) { return 'nenhum' }
  $fundo = $c[202].R; if ($c[366].R -ne $fundo -or $c[30].R -ne $fundo -or $fundo -gt 250) { return 'nenhum' }
  if ($c[330].R -eq $fundo -and $c[160].R -eq $fundo) { 'mensagem' } elseif ($c[330].R -eq $c[240].R -and $c[330].R -eq $c[160].R) { 'pedido' } else { 'nenhum' }
}
function EsperaAviso($qual, $s) { [bool](Espera { if ((AvisoDeBaixo) -eq $qual) { Start-Sleep -Milliseconds 900; (AvisoDeBaixo) -eq $qual } } $s) } # entra deslizando: vale quando para
function Pedido { Espera { @((Historico) -match 'Precisa do seu OK').Count -gt 0 } 60 }
function Apertar($nome) { if (-not (EsperaAviso 'pedido' 40)) { Foto 'sem-aviso'; Write-Host "       não achei o aviso com «$nome» na tela"; return }; ClicarNaTela $(if ($nome -eq 'Aprovar') { 287 } else { 117 }) 94 }
function TocarNoAviso { if (EsperaAviso 'mensagem' 4) { ClicarNaTela 200 110; return }; Write-Host '       a mensagem já saiu da tela: abro a central de avisos'; ClicarNaTela 27 23; Start-Sleep 3; Foto 'central-aberta'; ClicarNaTela 200 740 }
function NaFrente { [Tela]::GetForegroundWindow() -eq (Janela).MainWindowHandle }
function PresaNaFrente { ([Tela]::GetWindowLong((Janela).MainWindowHandle, -20) -band 8) -ne 0 }
# O que fica à vista no meio da janela do app: serve para saber quem está por cima de quem
function PorCima { $p = New-Object Tela+P; $p.x = 700; $p.y = 400; [Tela]::GetAncestor([Tela]::WindowFromPoint($p), 2) }
function Historico { @(powershell.exe -NoProfile -Command "[void][Windows.UI.Notifications.ToastNotificationManager,Windows.UI.Notifications,ContentType=WindowsRuntime]; [Windows.UI.Notifications.ToastNotificationManager]::History.GetHistory('$ESQUEMA') | ForEach-Object { `$_.Content.GetXml() }") }

# tela maior que a janela, e o navegador sem as telas de boas-vindas
powershell.exe -NoProfile -Command 'Set-DisplayResolution -Width 1600 -Height 900 -Force' | Out-Null; Start-Sleep 2
foreach ($nav in 'Microsoft\Edge', 'Google\Chrome') { $k = "HKLM:\SOFTWARE\Policies\$nav"; New-Item $k -Force | Out-Null; if ($nav -like '*Edge') { New-ItemProperty $k HideFirstRunExperience -Value 1 -PropertyType DWord -Force | Out-Null }; New-ItemProperty $k DefaultBrowserSettingEnabled -Value 0 -PropertyType DWord -Force | Out-Null }

# esta máquina vem com "Não incomodar" ligado: desliga na central de avisos, que abre pelo relógio, para os avisos aparecerem na tela
ClicarNaTela 27 23; Start-Sleep 3; ClicarNaTela 41 379; Start-Sleep 1; Foto 'nao-incomodar-desligado'; Tecla '{ESC}'

if ($comAtualizar) {
Write-Host '== instalar como usuário comum, sem administrador'
# o Windows Server proíbe isto por padrão; 0 é o padrão do Windows 10 e 11
New-Item 'HKLM:\SOFTWARE\Policies\Microsoft\Windows\Installer' -Force | New-ItemProperty -Name DisableMSI -Value 0 -PropertyType DWord -Force | Out-Null
$publica = 'C:\Users\Public\prova.msi'; Copy-Item $Msi $publica; $senha = 'Pr0va!' + [guid]::NewGuid().ToString('N').Substring(0, 12)
New-LocalUser comum -Password (ConvertTo-SecureString $senha -AsPlainText -Force) | Out-Null; Add-LocalGroupMember -SID 'S-1-5-32-545' -Member comum -ErrorAction SilentlyContinue
$cred = New-Object pscredential 'comum', (ConvertTo-SecureString $senha -AsPlainText -Force)
$i = Start-Process msiexec -ArgumentList '/i', $publica, '/qn', '/norestart' -Credential $cred -LoadUserProfile -WorkingDirectory 'C:\Users\Public' -Wait -PassThru
Confere 'usuário comum instala sem permissão de administrador' ($i.ExitCode -eq 0 -and (Test-Path 'C:\Users\comum\AppData\Local\Minha Vida\Minha Vida.exe')) "código $($i.ExitCode)"
$i = Start-Process msiexec -ArgumentList '/x', $publica, '/qn', '/norestart' -Credential $cred -LoadUserProfile -WorkingDirectory 'C:\Users\Public' -Wait -PassThru
Confere 'e desinstala também' ($i.ExitCode -eq 0 -and -not (Test-Path 'C:\Users\comum\AppData\Local\Minha Vida\Minha Vida.exe')) "código $($i.ExitCode)"
}

Write-Host '== instalar'
$i = Start-Process msiexec -ArgumentList '/i', "`"$Msi`"", '/qn', '/norestart', '/l*v', "`"$Fotos\instalar.log`"" -Wait -PassThru
Confere 'instalador termina sem erro' ($i.ExitCode -eq 0) "código $($i.ExitCode)"
Confere 'programa no lugar' (Test-Path $PROGRAMA)
$menu = Get-ChildItem (Join-Path $env:APPDATA 'Microsoft\Windows\Start Menu\Programs') -Recurse -Filter 'Minha Vida*.lnk'; Confere 'atalho no menu Iniciar' ([bool]$menu)
$mesa = Get-ChildItem ([Environment]::GetFolderPath('Desktop')) -Filter 'Minha Vida*.lnk'; Confere 'atalho na área de trabalho' ([bool]$mesa)
$v1 = (Instalado).DisplayVersion; Confere 'aparece em Aplicativos instalados' ([bool]$v1); Write-Host "       versão $v1, em $((Instalado).PSParentPath)"
if (-not (Test-Path $PROGRAMA)) { Get-ChildItem $env:LOCALAPPDATA -Recurse -Filter 'Minha Vida.exe' -ErrorAction SilentlyContinue | ForEach-Object FullName; throw 'sem programa' }
Confere 'ícone próprio no programa' ([System.Drawing.Icon]::ExtractAssociatedIcon($PROGRAMA).ToBitmap().GetPixel(16, 14).R -gt 150)

Write-Host '== o que o instalador entrega ao Windows'
try { . (Join-Path $PSScriptRoot 'contrato-windows.ps1') } catch { Confere 'o contrato do instalador foi lido' $false $_ }

Write-Host '== abrir como o dono abre (atalho, servidor de verdade, sem entrar)'
Start-Process $menu[0].FullName; [void](Espera { Janela } 60); Start-Sleep 6; if (Janela) { Arrumar }
Foto 'aberto-pelo-atalho'; Confere 'abre pelo atalho do menu' ([bool](Janela)); Registro; Fechar

Write-Host '== servidor de demonstração'
$env:TZ = 'America/Sao_Paulo'
$sv = Start-Process node -ArgumentList 'ferramentas/servidor-teste.mjs', $PORTA, "$env:RUNNER_TEMP\mv-servidor" -WorkingDirectory $RAIZ -PassThru -WindowStyle Hidden -RedirectStandardOutput "$Fotos\servidor.log" -RedirectStandardError "$Fotos\servidor-erros.log"
Confere 'servidor de demonstração no ar' ([bool](Espera { (Invoke-WebRequest "$BASE/saude").StatusCode -eq 200 } 30))
Remove-Item Env:TZ
$script:cookie = [regex]::Match((curl.exe -s -o NUL -D - "$BASE/auth/dev" | Out-String), 'mv_s=[^;\s]+').Value
$env:MV_TESTE = $BASE

Write-Host '== entrar pelo navegador'
Confere 'a prova começa sem sessão nenhuma guardada' (-not (Test-Path (Join-Path $DADOS 'dados\sessao.properties')))
Abrir; Clicar 683 630; $sessao = Join-Path $DADOS 'dados\sessao.properties'
$ok = Espera { (Test-Path $sessao) -and (Select-String -Quiet '^t=' $sessao) } 45
Start-Sleep 3; Foto 'depois-do-navegador'; Confere 'depois do login a janela vem para a frente, sem ficar presa lá' ((NaFrente) -and -not (PresaNaFrente)); Confere 'login: navegador abre, volta pelo endereço local e o app entra' ([bool]$ok)
Confere 'sessão guardada cifrada pelo Windows' ((Get-Content $sessao -Raw -ErrorAction SilentlyContinue) -match '(?m)^t=dpapi')
Get-Process msedge, chrome, firefox -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue; Start-Sleep 1
if (-not $ok) { Arrumar; Clicar 683 688; Start-Sleep 4 }
Arrumar; Tecla '^1'; Start-Sleep 2; Foto 'hoje'

Write-Host '== usar'
Clicar 760 600; Tecla '^4'; Start-Sleep 1; Clicar 444 142; Tecla 'Prova no Windows'; Tecla '{ENTER}'
Confere 'tarefa criada chega ao servidor' ([bool](Espera { (Docs | ConvertTo-Json -Depth 20 -Compress) -match 'Prova no Windows' } 20)); Foto 'tarefas'
Tecla '^3'; Start-Sleep 1; Foto 'agenda'; Tecla '^9'; Start-Sleep 3; Foto 'zzz'

foreach ($roteiroDaVez in $nomes) { if (-not (Test-Path (Join-Path $ROTEIROS "$roteiroDaVez.ps1"))) { Write-Host "       $roteiroDaVez não tem roteiro de Windows"; continue }; . (Join-Path $ROTEIROS "$roteiroDaVez.ps1")
  if (Janela) { Confere "depois de ${roteiroDaVez}: a janela não ficou presa na frente das outras" (-not (PresaNaFrente)) } }
Registro; if (Janela) { Fechar }
if (-not $comAtualizar) { Stop-Process -Id $sv.Id -Force -ErrorAction SilentlyContinue; Write-Host "== $($script:falhas) falha(s), $(if ($Rapido) { 'modo rápido' } else { 'parte usar' })"; exit [int]($script:falhas -gt 0) }

. (Join-Path $ROTEIROS 'atualizar.ps1')

Write-Host '== desinstalar'
$id = (Instalado).PSChildName; $u = Start-Process msiexec -ArgumentList '/x', $id, '/qn', '/norestart' -Wait -PassThru
Confere 'desinstala sem erro' ($u.ExitCode -eq 0) "código $($u.ExitCode)"; Confere 'não sobra programa nem atalho' (-not (Test-Path $PROGRAMA) -and -not (Test-Path $menu[0].FullName) -and -not ($mesa -and (Test-Path $mesa[0].FullName)))
Confere 'os dados ficam' (Test-Path $sessao)

if ($Antigo) {
  Write-Host '== partindo do instalador que o dono já tem'
  Remove-Item -Recurse -Force $DADOS; Remove-Item -Force "$apl\*"
  $i = Start-Process msiexec -ArgumentList '/i', "`"$Antigo`"", '/qn', '/norestart' -Wait -PassThru; $v0 = (Instalado).DisplayVersion
  Confere "instalada a $v0" ($i.ExitCode -eq 0 -and $v0 -eq '1.3.0')
  Abrir; Clicar 683 688; Confere 'entrou' ([bool](Espera { (Test-Path $sessao) -and (Select-String -Quiet '^t=dpapi' $sessao) } 20)); Get-Process msedge, chrome -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue; Arrumar
  Tecla '^4'; Start-Sleep 1; Clicar 444 142; Tecla 'Criada na versao antiga'; Tecla '{ENTER}'; Confere 'tarefa criada na versão antiga' ([bool](Espera { (Docs | ConvertTo-Json -Depth 20 -Compress) -match 'Criada na versao antiga' } 20)); Foto 'antiga'; Fechar
  $t0 = (Select-String '^t=' $sessao).Line; $marca = Join-Path $DADOS 'dados\marca-da-prova.txt'; Set-Content $marca 'fica'
  # publica com a mesma ferramenta e os mesmos campos do servidor do dono: o instalador novo de verdade
  $gradle = Get-Content "$RAIZ\android\desktop\build.gradle.kts" -Raw; $cod = [int][regex]::Match($gradle, 'mv\.codigo"\)\.getOrElse\("(\d+)"').Groups[1].Value; $nome = [regex]::Match($gradle, 'mv\.versao"\)\.getOrElse\("([\d.]+)"').Groups[1].Value
  Copy-Item $Msi "$apl\minha-vida-$cod.msi"; @{ codigo = $cod; nome = $nome; arquivo = "minha-vida-$cod.msi"; tamanho = (Get-Item $Msi).Length; sha256 = (Get-FileHash $Msi).Hash.ToLower() } | ConvertTo-Json | Set-Content -Encoding utf8NoBOM "$apl\versao-windows.json"
  Abrir; Tecla '^,'; Start-Sleep 3; Foto 'antiga-ajustes'; Clicar 640 510; Start-Sleep 2; Foto 'antiga-atualizando'
  Confere "a $v0 se atualiza para $nome pelo botão de Ajustes" ([bool](Espera { (Instalado).DisplayVersion -eq $nome } 150)) "ficou $((Instalado).DisplayVersion)"
  Confere 'uma instalação só' (@(Instalado).Count -eq 1); Confere 'abre sozinho depois' ([bool](Espera { Janela } 60)); Start-Sleep 6; if (Janela) { Arrumar }
  Confere 'o login é o mesmo, sem entrar de novo' ((Select-String '^t=' $sessao).Line -eq $t0); Confere 'os dados do aparelho ficaram' ((Get-Content $marca) -eq 'fica')
  Tecla '^4'; Start-Sleep 2; Foto 'nova-com-a-tarefa-antiga'; Tecla '^,'; Start-Sleep 2; Foto 'nova-ajustes'
  Confere 'e a tarefa antiga está na conta' ((Docs | ConvertTo-Json -Depth 20 -Compress) -match 'Criada na versao antiga')
  [void](PedirAgente 'trabalho aprovar cinco'); $nota = Start-Process notepad -PassThru; $antes = Decisoes; [void](Pedido); Apertar 'Aprovar'; Confere 'e já aprova pelo aviso' ([bool](Espera { (Decisoes) -eq "$antes once".Trim() } 20)) (Decisoes)
  Stop-Process -Id $nota.Id -Force -ErrorAction SilentlyContinue; Registro; Fechar; Start-Process msiexec -ArgumentList '/x', (Instalado).PSChildName, '/qn', '/norestart' -Wait
}
Stop-Process -Id $sv.Id -Force -ErrorAction SilentlyContinue
Write-Host "== $($script:falhas) falha(s)"; exit [int]($script:falhas -gt 0)
