# Prova do app de computador num Windows de verdade (a máquina do GitHub): instala, abre, entra, usa, atualiza e desinstala, com fotos.
#   pwsh ferramentas/prova-windows.ps1 -Msi <instalador> -Novo <instalador mais novo> [-Antigo <instalador já entregue>] -Fotos <pasta>
# Usa só o servidor de demonstração (ferramentas/servidor-teste.mjs). Os cliques são em pontos da janela de 1366x820, a mesma medida de ferramentas/tela-pc.sh.
# NÃO rode no seu computador: ele instala, atualiza e remove o Minha Vida, mexe no mouse e muda a resolução da tela.
param([Parameter(Mandatory)][string]$Msi, [Parameter(Mandatory)][string]$Novo, [string]$Antigo, [Parameter(Mandatory)][string]$Fotos)
$ErrorActionPreference = 'Stop'
if (-not $env:GITHUB_ACTIONS) { throw 'Esta prova é só para a máquina do GitHub.' }
Add-Type -AssemblyName System.Windows.Forms, System.Drawing, UIAutomationClient, UIAutomationTypes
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
  [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
  [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
  [DllImport("user32.dll")] public static extern void mouse_event(uint f, uint x, uint y, uint d, UIntPtr e);
}
'@
[void][Tela]::SetProcessDPIAware()
New-Item -ItemType Directory -Force $Fotos | Out-Null
$RAIZ = Split-Path $PSScriptRoot; $PORTA = 8790; $BASE = "http://127.0.0.1:$PORTA"
$PROGRAMA = Join-Path $env:LOCALAPPDATA 'Minha Vida\Minha Vida.exe'; $DADOS = Join-Path $env:LOCALAPPDATA 'Minha Vida Dados-teste'
$script:falhas = 0; $script:n = 0

function Confere($nome, $ok, $detalhe = '') { if ($ok) { Write-Host "OK     $nome" } else { $script:falhas++; Write-Host "FALHA  $nome  $detalhe" } }
function Espera([scriptblock]$f, $s = 30) { $fim = (Get-Date).AddSeconds($s); while ((Get-Date) -lt $fim) { try { $r = & $f; if ($r) { return $r } } catch {}; Start-Sleep -Milliseconds 400 }; return $null }
function Foto($nome) {
  $script:n++; $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds; $i = New-Object System.Drawing.Bitmap $b.Width, $b.Height
  $g = [System.Drawing.Graphics]::FromImage($i); $g.CopyFromScreen($b.Location, [System.Drawing.Point]::Empty, $b.Size); $g.Dispose()
  $i.Save((Join-Path $Fotos ('{0:d2}-{1}.png' -f $script:n, $nome))); $i.Dispose()
}
function Janela { (Get-Process 'Minha Vida' -ErrorAction SilentlyContinue | Where-Object { $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -eq 'Minha Vida' } | Select-Object -First 1) }
function Arrumar {
  $h = (Janela).MainWindowHandle; $w = New-Object Tela+R; $c = New-Object Tela+R
  [void][Tela]::GetWindowRect($h, [ref]$w); [void][Tela]::GetClientRect($h, [ref]$c)
  [void][Tela]::MoveWindow($h, 0, 0, 1366 + ($w.r - $w.l) - $c.r, 820 + ($w.b - $w.t) - $c.b, $true); [void][Tela]::SetForegroundWindow($h); Start-Sleep 2
}
function Clicar($x, $y) { $p = New-Object Tela+P; $p.x = $x; $p.y = $y; [void][Tela]::ClientToScreen((Janela).MainWindowHandle, [ref]$p); [void][Tela]::SetCursorPos($p.x, $p.y); Start-Sleep -Milliseconds 200; [Tela]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 60; [Tela]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 900 }
function ClicarNaTela($daDireita, $deBaixo) { $b = [System.Windows.Forms.Screen]::PrimaryScreen.Bounds; [void][Tela]::SetCursorPos($b.Width - $daDireita, $b.Height - $deBaixo); Start-Sleep -Milliseconds 300; [Tela]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep -Milliseconds 60; [Tela]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero) }
function Tecla($t) { [System.Windows.Forms.SendKeys]::SendWait($t); Start-Sleep -Milliseconds 900 }
function Abrir { Start-Process $PROGRAMA; $j = Espera { Janela } 60; if (-not $j) { Foto 'nao-abriu'; Registro; throw 'a janela não apareceu' }; Start-Sleep 5; Arrumar }
function Fechar { $j = Janela; if ($j) { [void]$j.CloseMainWindow(); [void](Espera { -not (Get-Process 'Minha Vida' -ErrorAction SilentlyContinue) } 20) }; Confere 'fecha pelo X e o processo termina' (-not (Get-Process 'Minha Vida' -ErrorAction SilentlyContinue)) }
function Registro { Get-ChildItem $env:LOCALAPPDATA -Filter 'Minha Vida*' -Directory | ForEach-Object { $r = Join-Path $_.FullName 'cache\registro.txt'; if (Test-Path $r) { Write-Host "--- $r"; Get-Content $r -TotalCount 60 } } }
function Instalado { foreach ($k in 'HKCU:\Software', 'HKLM:\Software', 'HKLM:\Software\WOW6432Node') { Get-ChildItem "$k\Microsoft\Windows\CurrentVersion\Uninstall" -ErrorAction SilentlyContinue | ForEach-Object { Get-ItemProperty -LiteralPath $_.PSPath -ErrorAction SilentlyContinue } | Where-Object { $_.PSObject.Properties['DisplayName'] -and $_.DisplayName -eq 'Minha Vida' } } }
function Docs { Invoke-RestMethod "$BASE/api/docs" -Headers @{ Cookie = $script:cookie } }

# avisos: conversa e pedido pela API do servidor de demonstração, botão clicado pela acessibilidade do Windows, no próprio aviso
function Api($m, $u, $b) { $h = @{ Cookie = $script:cookie; Origin = $BASE }; if ($b) { Invoke-RestMethod "$BASE$u" -Method $m -Headers $h -ContentType 'application/json' -Body ($b | ConvertTo-Json) } else { Invoke-RestMethod "$BASE$u" -Method $m -Headers $h } }
function Decisoes { (Invoke-WebRequest "$BASE/teste/decisoes" -Method Post).Content | ForEach-Object { if ($_ -is [byte[]]) { [Text.Encoding]::UTF8.GetString($_) } else { $_ } } }
function PedirAgente($t) { $c = Api POST '/api/hermes/conversas' @{}; [void](Api POST "/api/hermes/conversas/$($c.id)/enviar" @{ texto = $t; modoDaConversa = $true }); $c.id }
function NoAviso($nome) {
  $c = New-Object System.Windows.Automation.PropertyCondition ([System.Windows.Automation.AutomationElement]::ClassNameProperty), 'Windows.UI.Core.CoreWindow'
  foreach ($j in [System.Windows.Automation.AutomationElement]::RootElement.FindAll('Children', $c)) { $e = $j.FindFirst('Descendants', (New-Object System.Windows.Automation.PropertyCondition ([System.Windows.Automation.AutomationElement]::NameProperty), $nome)); if ($e) { return $e } }
}
function Apertar($nome) { $e = Espera { NoAviso $nome } 12; if (-not $e) { return $false }; $e.GetCurrentPattern([System.Windows.Automation.InvokePattern]::Pattern).Invoke(); $true }
function Historico { @(powershell.exe -NoProfile -Command "[void][Windows.UI.Notifications.ToastNotificationManager,Windows.UI.Notifications,ContentType=WindowsRuntime]; [Windows.UI.Notifications.ToastNotificationManager]::History.GetHistory('app.minhavida.pc') | ForEach-Object { `$_.Content.GetXml() }") }

# tela maior que a janela, e o navegador sem as telas de boas-vindas
powershell.exe -NoProfile -Command 'Set-DisplayResolution -Width 1600 -Height 900 -Force' | Out-Null; Start-Sleep 2
foreach ($nav in 'Microsoft\Edge', 'Google\Chrome') { $k = "HKLM:\SOFTWARE\Policies\$nav"; New-Item $k -Force | Out-Null; if ($nav -like '*Edge') { New-ItemProperty $k HideFirstRunExperience -Value 1 -PropertyType DWord -Force | Out-Null }; New-ItemProperty $k DefaultBrowserSettingEnabled -Value 0 -PropertyType DWord -Force | Out-Null }

# esta máquina vem com "Não incomodar" ligado: desliga na central de avisos, que abre pelo relógio, para os avisos aparecerem na tela
ClicarNaTela 27 23; Start-Sleep 3; ClicarNaTela 41 379; Start-Sleep 1; Foto 'nao-incomodar-desligado'; Tecla '{ESC}'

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

Write-Host '== instalar'
$i = Start-Process msiexec -ArgumentList '/i', "`"$Msi`"", '/qn', '/norestart', '/l*v', "`"$Fotos\instalar.log`"" -Wait -PassThru
Confere 'instalador termina sem erro' ($i.ExitCode -eq 0) "código $($i.ExitCode)"
Confere 'programa no lugar' (Test-Path $PROGRAMA)
$menu = Get-ChildItem (Join-Path $env:APPDATA 'Microsoft\Windows\Start Menu\Programs') -Recurse -Filter 'Minha Vida*.lnk'; Confere 'atalho no menu Iniciar' ([bool]$menu)
$mesa = Get-ChildItem ([Environment]::GetFolderPath('Desktop')) -Filter 'Minha Vida*.lnk'; Confere 'atalho na área de trabalho' ([bool]$mesa)
$v1 = (Instalado).DisplayVersion; Confere 'aparece em Aplicativos instalados' ([bool]$v1); Write-Host "       versão $v1, em $((Instalado).PSParentPath)"
if (-not (Test-Path $PROGRAMA)) { Get-ChildItem $env:LOCALAPPDATA -Recurse -Filter 'Minha Vida.exe' -ErrorAction SilentlyContinue | ForEach-Object FullName; throw 'sem programa' }
Confere 'ícone próprio no programa' ([System.Drawing.Icon]::ExtractAssociatedIcon($PROGRAMA).ToBitmap().GetPixel(16, 14).R -gt 150)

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
[Environment]::SetEnvironmentVariable('MV_TESTE', $BASE, 'User'); [Environment]::SetEnvironmentVariable('MV_TESTE', $BASE, 'Machine') # o botão do aviso é aberto pelo Windows, não por este roteiro

Write-Host '== entrar pelo navegador'
Abrir; Clicar 683 630; $sessao = Join-Path $DADOS 'dados\sessao.properties'
$ok = Espera { (Test-Path $sessao) -and (Select-String -Quiet '^t=' $sessao) } 45
Start-Sleep 3; Foto 'depois-do-navegador'; Confere 'login: navegador abre, volta pelo endereço local e o app entra' ([bool]$ok)
Confere 'sessão guardada cifrada pelo Windows' ((Get-Content $sessao -Raw -ErrorAction SilentlyContinue) -match '(?m)^t=dpapi')
Get-Process msedge, chrome, firefox -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue; Start-Sleep 1
if (-not $ok) { Arrumar; Clicar 683 688; Start-Sleep 4 }
Arrumar; Tecla '^1'; Start-Sleep 2; Foto 'hoje'

Write-Host '== usar'
Clicar 760 600; Tecla '^4'; Start-Sleep 1; Clicar 444 142; Tecla 'Prova no Windows'; Tecla '{ENTER}'
Confere 'tarefa criada chega ao servidor' ([bool](Espera { (Docs | ConvertTo-Json -Depth 20 -Compress) -match 'Prova no Windows' } 20)); Foto 'tarefas'
Tecla '^3'; Start-Sleep 1; Foto 'agenda'; Tecla '^9'; Start-Sleep 3; Foto 'zzz'
Tecla '^2'; Start-Sleep 1; Tecla 'lento, por favor'; Tecla '{ENTER}'; Start-Sleep 2; Foto 'rami-respondendo'
$nota = Start-Process notepad -PassThru; Start-Sleep 3; try { [void][Tela]::SetForegroundWindow($nota.MainWindowHandle) } catch {}
Confere 'outro programa na frente' ([Tela]::GetForegroundWindow() -ne (Janela).MainWindowHandle)
Confere 'a resposta da Rami vira aviso do Windows, com o texto dela' ([bool](Espera { (Historico) -match 'Linha 1 de 60' } 60)); Foto 'aviso-mensagem'

Write-Host '== aprovar e recusar pelo aviso do Windows'
[void](PedirAgente 'trabalho aprovar um'); Confere 'o pedido aparece com os botões' ([bool](Espera { NoAviso 'Aprovar' } 60)); Foto 'aviso-pedido'
(Historico) | Select-Object -Last 2 | ForEach-Object { Write-Host "       $_" }
Confere 'botão Aprovar' (Apertar 'Aprovar'); Confere 'a aprovação chega ao Hermes' ([bool](Espera { (Decisoes) -eq 'once' } 20)) (Decisoes); Start-Sleep 2; Foto 'aviso-aprovado'
Confere 'aprovar pelo aviso não rouba a frente' ([Tela]::GetForegroundWindow() -ne (Janela).MainWindowHandle)
Confere 'o aviso respondido sai' ([bool](Espera { -not ((Historico) -match 'Precisa do seu OK') } 15))
[void](PedirAgente 'trabalho aprovar dois'); Confere 'botão Recusar' ([bool](Espera { NoAviso 'Recusar' } 60) -and (Apertar 'Recusar')); Confere 'a recusa chega ao Hermes' ([bool](Espera { (Decisoes) -eq 'once deny' } 20)) (Decisoes)
function Responder($sim) { $p = (Api GET '/api/hermes/avisos?desde=1').pedidos[-1]; [void](Api POST "/api/hermes/execucoes/$($p.run)/aprovacao" @{ request_id = $p.id; escolha = $sim }) }
[void](PedirAgente 'trabalho aprovar tres'); [void](Espera { NoAviso 'Aprovar' } 60); Responder 'once'; Confere 'respondido em outro aparelho: o aviso sai sozinho' ([bool](Espera { -not ((Historico) -match 'Precisa do seu OK') } 25))
[void](PedirAgente 'trabalho aprovar quatro'); [void](Espera { NoAviso 'Aprovar' } 60); Responder 'deny'; $antes = Decisoes; [void](Apertar 'Aprovar')
Confere 'vencido: diz que não vale' ([bool](Espera { (Historico) -match 'já foi respondido|j. expirou' } 12)); Foto 'aviso-vencido'; Confere 'e não aprova nada' ((Decisoes) -eq $antes) (Decisoes)
Start-Process 'app.minhavida.pc://aviso/0000000000000000000000000000000000000000/sim'; Start-Sleep 5; Confere 'endereço inventado por outra página não aprova nada' ((Decisoes) -eq $antes); Foto 'endereco-inventado'
ClicarNaTela 27 23; Start-Sleep 2; Foto 'central-de-avisos'; Tecla '{ESC}'
Get-Process notepad -ErrorAction SilentlyContinue | Stop-Process -Force; [void][Tela]::SetForegroundWindow((Janela).MainWindowHandle); Start-Sleep 1; Foto 'rami-pronta'

Write-Host '== uma cópia só'
[void][Tela]::ShowWindow((Janela).MainWindowHandle, 6); Start-Sleep 1; $eu = (Janela).Id
Start-Process $PROGRAMA; Start-Sleep 6
Confere 'abrir de novo não cria outra janela' (@(Get-Process 'Minha Vida' | Where-Object { $_.MainWindowHandle -ne 0 }).Count -eq 1 -and (Janela).Id -eq $eu)
Confere 'abrir de novo traz a janela minimizada' (-not [Tela]::IsIconic((Janela).MainWindowHandle)); Confere 'e ela fica na frente' ([Tela]::GetForegroundWindow() -eq (Janela).MainWindowHandle); Foto 'segunda-abertura'
Registro; Fechar

Write-Host '== reabrir e atualizar pelo próprio app'
$apl = "$env:RUNNER_TEMP\mv-servidor\aplicativo"; New-Item -ItemType Directory -Force $apl | Out-Null; Copy-Item $Novo "$apl\novo.msi"
$v2 = [regex]::Match((Split-Path $Novo -Leaf), '\d+\.\d+\.\d+').Value
@{ codigo = 99; nome = $v2; arquivo = 'novo.msi'; tamanho = (Get-Item $Novo).Length; sha256 = (Get-FileHash $Novo).Hash.ToLower() } | ConvertTo-Json | Set-Content -Encoding utf8NoBOM "$apl\versao-windows.json"
Abrir; Foto 'reaberto'; Confere 'reabre com a sessão' (Select-String -Quiet '^t=dpapi' $sessao)
Tecla '^,'; Start-Sleep 3; Foto 'ajustes'; Clicar 640 510; Start-Sleep 2; Foto 'atualizando'
Confere "atualiza para $v2 sozinho" ([bool](Espera { (Instalado).DisplayVersion -eq $v2 } 120)) "ficou $((Instalado).DisplayVersion)"
Confere 'só uma instalação registrada' (@(Instalado).Count -eq 1)
Confere 'abre de novo depois de atualizar' ([bool](Espera { Janela } 60)); Start-Sleep 5; if (Janela) { Arrumar }; Foto 'atualizado'
Confere 'continua com a sessão depois de atualizar' (Select-String -Quiet '^t=dpapi' $sessao); Registro; Fechar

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
  [void](PedirAgente 'trabalho aprovar cinco'); $nota = Start-Process notepad -PassThru; $antes = Decisoes; Confere 'e já aprova pelo aviso' ([bool](Espera { NoAviso 'Aprovar' } 60) -and (Apertar 'Aprovar') -and [bool](Espera { (Decisoes) -eq "$antes once".Trim() } 20)) (Decisoes)
  Stop-Process -Id $nota.Id -Force -ErrorAction SilentlyContinue; Registro; Fechar; Start-Process msiexec -ArgumentList '/x', (Instalado).PSChildName, '/qn', '/norestart' -Wait
}
Stop-Process -Id $sv.Id -Force -ErrorAction SilentlyContinue
Write-Host "== $($script:falhas) falha(s)"; exit [int]($script:falhas -gt 0)
