# Em silêncio (Ajustes, "Silenciar por 1 hora"), no Windows: a mensagem não notifica, o pedido de aprovação sim, com os botões; com "Voltar a avisar", a seguinte notifica.
$prefs = Join-Path $DADOS 'dados\prefs.properties'
function FimDoSilencio { $l = Select-String '^silencio\.ate=(\d+)' $prefs; if ($l) { [long]$l.Matches[0].Groups[1].Value } else { 0 } }
function Relogio { [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() }
function Pronta($t) { [bool](Espera { @((Api GET '/api/hermes/avisos?desde=1').mensagens | Where-Object { $_.texto -like "*Terminou o*$t*" }).Count -gt 0 } 60) } # a mensagem que conta o fim do agente está no servidor
$duasVoltas = 20 # o app pergunta ao servidor de 8 em 8 s

Write-Host '== em silêncio'
[void][Tela]::SetForegroundWindow((Janela).MainWindowHandle); Start-Sleep 1; Clicar 45 58; Tecla '^,'; Start-Sleep 2; Clicar 650 203; Confere 'silenciado pela tela' ([bool](Espera { (FimDoSilencio) -gt (Relogio) } 5)); Foto 'silencio-ligado'
$nota = Start-Process notepad -PassThru; Start-Sleep 3; try { [void][Tela]::SetForegroundWindow($nota.MainWindowHandle) } catch {}; Confere 'outro programa na frente' ([Tela]::GetForegroundWindow() -ne (Janela).MainWindowHandle)
$quieto = PedirAgente 'trabalho de gastos chamado quieto'; Confere 'a mensagem está no servidor' (Pronta 'Quieto'); Start-Sleep $duasVoltas; Confere 'em silêncio a mensagem não vira aviso' (-not ((Historico) -match 'Quieto')); Foto 'silencio-sem-aviso'
Confere 'e está na conversa' ((Api GET "/api/hermes/conversas/$quieto/mensagens" | ConvertTo-Json -Depth 20 -Compress) -match 'Terminou o .Quieto')
$antes = Decisoes; [void](PedirAgente 'trabalho aprovar chamado urgente'); Confere 'o pedido aparece em silêncio' ([bool](Espera { (Historico) -match 'Precisa do seu OK: Urgente' } 60)); Confere 'com os dois botões' ([bool]((Historico) -match 'content="Aprovar".*content="Recusar"')); Confere 'na tela' (EsperaAviso 'pedido' 40); Foto 'silencio-pedido'
Apertar 'Aprovar'; Confere 'e o botão aprova' ([bool](Espera { (Decisoes) -eq "$antes once".Trim() } 20)) (Decisoes)
Confere 'a mensagem do fim dele está no servidor' (Pronta 'Urgente'); Start-Sleep $duasVoltas; Confere 'e também não vira aviso' (-not ((Historico) -match 'Terminou o .(Quieto|Urgente)'))

Write-Host '== voltar a avisar'
[void][Tela]::SetForegroundWindow((Janela).MainWindowHandle); Start-Sleep 2; Foto 'silencio-ainda'; Clicar 640 235; Confere 'voltar a avisar tira o silêncio' ([bool](Espera { (FimDoSilencio) -le (Relogio) } 5)); Foto 'silencio-desligado'
try { [void][Tela]::SetForegroundWindow($nota.MainWindowHandle) } catch {}; Start-Sleep $duasVoltas; Confere 'as que chegaram durante não aparecem depois' (-not ((Historico) -match 'Terminou o .(Quieto|Urgente)'))
[void](PedirAgente 'trabalho de contas chamado seguinte'); Confere 'a seguinte vira aviso' ([bool](Espera { (Historico) -match 'Terminou o .Seguinte' } 60)); Foto 'silencio-seguinte'; Confere 'só ela' (-not ((Historico) -match 'Terminou o .(Quieto|Urgente)'))
Stop-Process -Id $nota.Id -Force -ErrorAction SilentlyContinue; [void][Tela]::SetForegroundWindow((Janela).MainWindowHandle); Start-Sleep 1
