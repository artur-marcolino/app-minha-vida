# A janela e o programa em outro estado: minimizado, com outra janela por cima, maximizado, fechado com aviso na tela, fechado sem conexão e chamado com o programa fechado.
function Cair($ms) { [void](Invoke-RestMethod "$BASE/teste/cair?ms=$ms" -Method Post) }
function Responder($sim) { $p = (Api GET '/api/hermes/avisos?desde=1').pedidos[-1]; [void](Api POST "/api/hermes/execucoes/$($p.run)/aprovacao" @{ request_id = $p.id; escolha = $sim }) }
function BlocoDeNotas { $n = Start-Process notepad -PassThru; [void](Espera { $n.Refresh(); $n.MainWindowHandle -ne 0 } 15); [void][Tela]::MoveWindow($n.MainWindowHandle, 100, 100, 1200, 640, $true); [void][Tela]::SetForegroundWindow($n.MainWindowHandle); Start-Sleep 1; $n }

Write-Host '== minimizada: tocar no aviso traz a conversa'
$bloco = BlocoDeNotas; [void][Tela]::ShowWindow((Janela).MainWindowHandle, 6); Start-Sleep 1
[void](PedirAgente 'trabalho de contas chamado minimo'); Confere 'a mensagem chega com a janela minimizada' ([bool](Espera { (Historico) -match 'Terminou o .Minimo' } 60)); Confere 'e a janela continua minimizada' ([Tela]::IsIconic((Janela).MainWindowHandle))
Confere 'toca no aviso' (TocarNoAviso '*Terminou o*Minimo*') ; Start-Sleep 4; Foto 'aviso-tocado'
Confere 'a janela volta e fica na frente' (-not [Tela]::IsIconic((Janela).MainWindowHandle) -and (NaFrente)); Confere 'o aviso lido sai da central' ([bool](Espera { -not ((Historico) -match 'Terminou o .Minimo') } 12))

Write-Host '== outra janela por cima'
Confere 'o app cobre o bloco de notas quando está na frente' ((PorCima) -eq (Janela).MainWindowHandle)
[void][Tela]::SetForegroundWindow($bloco.MainWindowHandle); Start-Sleep 1; Confere 'e o bloco de notas cobre o app quando o dono passa para ele' ((PorCima) -eq $bloco.MainWindowHandle); Foto 'outra-por-cima'

Write-Host '== maximizada'
[void][Tela]::ShowWindow((Janela).MainWindowHandle, 3); Start-Sleep 2; Fechar; Start-Process $PROGRAMA; [void](Espera { Janela } 60); Start-Sleep 5; Foto 'maximizada'
Confere 'reabre maximizada' ([Tela]::IsZoomed((Janela).MainWindowHandle)); [void][Tela]::ShowWindow((Janela).MainWindowHandle, 9); Start-Sleep 1; Arrumar
[void][Tela]::ShowWindow((Janela).MainWindowHandle, 3); Start-Sleep 1; [void][Tela]::ShowWindow((Janela).MainWindowHandle, 6); Start-Sleep 1; Start-Process $PROGRAMA; Start-Sleep 5; Confere 'minimizada e chamada de novo, volta maximizada' ([Tela]::IsZoomed((Janela).MainWindowHandle)); [void][Tela]::ShowWindow((Janela).MainWindowHandle, 9); Start-Sleep 1; Arrumar

Write-Host '== fechada com um pedido na tela'
[void](PedirAgente 'trabalho aprovar chamado orfao'); [void](Pedido); $antes = Decisoes; Fechar; Confere 'fechar tira o aviso, que ninguém mais escutaria' ([bool](Espera { -not ((Historico) -match 'Precisa do seu OK') } 12)); Responder 'deny'; $antes = Decisoes
Start-Process 'app.minhavida.pc://aviso/0000000000000000000000000000000000000000/sim'; Confere 'endereço de aviso com o programa fechado abre o programa' ([bool](Espera { Janela } 60)); Start-Sleep 5; Arrumar; Foto 'aberto-pelo-endereco'; Confere 'e não aprova nada' ((Decisoes) -eq $antes)

Write-Host '== fechada sem conexão'
Clicar 45 58; Tecla '^4'; Start-Sleep 1; Cair 20000; Clicar 444 142; Tecla 'Guardada sem rede'; Tecla '{ENTER}'; Start-Sleep 1; Fechar; Start-Sleep 14; Cair 0
Confere 'não subiu enquanto estava sem rede' (-not ((Docs | ConvertTo-Json -Depth 20 -Compress) -match 'Guardada sem rede')); Abrir; Confere 'e sobe quando o programa abre de novo' ([bool](Espera { (Docs | ConvertTo-Json -Depth 20 -Compress) -match 'Guardada sem rede' } 25))

Write-Host '== o que fica neste usuário'
$k = 'HKCU:\Software\Classes'; $c = (Get-Item "$k\app.minhavida.pc\shell\open\command").GetValue(''); Confere 'o endereço dos avisos chama este programa' ($c.StartsWith("`"$PROGRAMA`" ") -and $c.EndsWith(' "%1"')) $c; Confere 'e é um protocolo' ((Get-Item "$k\app.minhavida.pc").GetValueNames() -contains 'URL Protocol')
$i = Get-ItemProperty "$k\AppUserModelId\app.minhavida.pc"; Confere 'os avisos saem com o nome do app' ($i.DisplayName -eq 'Minha Vida')
$reg = Get-Content (Join-Path $DADOS 'cache\registro.txt'); Confere 'sem erros no registro do programa' (-not ($reg -match '^E/|Exception|^W/(?!Avisos: não consegui perguntar)')) (($reg -match '^E/|Exception|^W/') -join ' ; ')
Confere 'os certificados do Windows foram somados' (Test-Path (Join-Path $DADOS 'cache\certificados.p12'))
Stop-Process -Id $bloco.Id -Force -ErrorAction SilentlyContinue; [void][Tela]::SetForegroundWindow((Janela).MainWindowHandle)
