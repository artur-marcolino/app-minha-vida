# Silenciar as mensagens da Rami por uma hora, no Windows: em silêncio a mensagem não vira aviso e o pedido vira; "Voltar a avisar" traz os avisos de volta. As peças vêm de prova-windows.ps1.
$PREFS = Join-Path $DADOS 'dados\prefs.properties'
function Marca($k) { $m = Select-String "^silencio\.$k=(\d+)" $PREFS -ErrorAction SilentlyContinue; if ($m) { [long]$m.Matches[0].Groups[1].Value } else { [long]0 } }
function AgoraMs { [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() }
# pelo ícone: logo depois de a janela voltar de minimizada, o atalho Ctrl+vírgula não chega ao programa
function Ajustes { [void][Tela]::ShowWindow((Janela).MainWindowHandle, 9); [void][Tela]::SetForegroundWindow((Janela).MainWindowHandle); Start-Sleep 1; Clicar 45 700; Start-Sleep 2 }
function Minimizar { [void][Tela]::ShowWindow((Janela).MainWindowHandle, 6); Start-Sleep 1 }
# A mensagem existe no servidor e o programa já perguntou três vezes (de 8 em 8 s): só então "não avisou" quer dizer alguma coisa
function Saiu($nome) { [bool](Espera { (Api GET '/api/hermes/avisos?desde=1').mensagens | Where-Object { $_.texto -match "Terminou o .$nome" } } 60) }
function Calou($nome) { if (-not (Saiu $nome)) { Write-Host '       a mensagem não saiu'; return $false }; Start-Sleep 25; -not ((Historico) -match "Terminou o .$nome") }

Write-Host '== silenciar por uma hora'
Arrumar; Ajustes; Foto 'silencio-normal'; Clicar 650 203; Foto 'silencio-ligado'
Confere 'silencia por uma hora, pela tela de Ajustes' ([bool](Espera { (Marca 'ate') - (Marca 'de') -eq 3600000 -and (Marca 'ate') -gt (AgoraMs) } 5)) "de $(Marca 'de') até $(Marca 'ate')"; Minimizar
[void](PedirAgente 'trabalho de contas chamado calada'); Confere 'em silêncio, a mensagem não notifica' (Calou 'Calada')
$antes = Decisoes; [void](PedirAgente 'trabalho aprovar chamado urgente'); Confere 'em silêncio, o pedido aparece com os botões' ([bool](Pedido) -and (EsperaAviso 'pedido' 40)); Foto 'silencio-pedido'
Apertar 'Aprovar'; Confere 'e o botão Aprovar vale' ([bool](Espera { (Decisoes) -eq "$antes once".Trim() } 20)) (Decisoes)

Write-Host '== fechar e abrir mantém'
$ate = Marca 'ate'; Fechar; Abrir; Ajustes; Foto 'silencio-reaberto'; Minimizar; [void](PedirAgente 'trabalho de contas chamado reaberta')
Confere 'reaberto, continua em silêncio' ((Calou 'Reaberta') -and (Marca 'ate') -eq $ate)

Write-Host '== voltar a avisar'
Ajustes; Clicar 650 232; Foto 'silencio-tirado'; Confere '"Voltar a avisar" tira' ([bool](Espera { (Marca 'ate') -le (AgoraMs) } 5)); Minimizar
[void](PedirAgente 'trabalho de contas chamado seguinte'); Confere 'a mensagem seguinte notifica' ([bool](Espera { (Historico) -match 'Terminou o .Seguinte' } 60)); Foto 'silencio-seguinte'
Confere 'e as que chegaram em silêncio não' (-not ((Historico) -match 'Terminou o .(Calada|Reaberta|Urgente)'))
[void][Tela]::ShowWindow((Janela).MainWindowHandle, 9); [void][Tela]::SetForegroundWindow((Janela).MainWindowHandle); Start-Sleep 1
