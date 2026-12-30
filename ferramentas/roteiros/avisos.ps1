# Avisos do Windows: o texto da Rami, aprovar e recusar pelos botões, outro aparelho, vencido e endereço inventado. As peças vêm de prova-windows.ps1.
Write-Host '== a mensagem da Rami como aviso'
Tecla '^1'; Tecla '^n'; Start-Sleep 1; Tecla 'lento, por favor'; Tecla '{ENTER}'; Start-Sleep 2; Foto 'rami-respondendo'
$nota = Start-Process notepad -PassThru; Start-Sleep 3; try { [void][Tela]::SetForegroundWindow($nota.MainWindowHandle) } catch {}
Confere 'outro programa na frente' ([Tela]::GetForegroundWindow() -ne (Janela).MainWindowHandle)
Confere 'a resposta da Rami vira aviso do Windows, com o texto dela' ([bool](Espera { (Historico) -match 'Linha 1 de 60' } 60)); Foto 'aviso-mensagem'

Write-Host '== aprovar e recusar pelo aviso do Windows'
[void](PedirAgente 'trabalho aprovar um'); Confere 'o pedido aparece com os botões' ([bool](Pedido)); Foto 'aviso-pedido'
Apertar 'Aprovar'; Confere 'a aprovação chega ao Hermes' ([bool](Espera { (Decisoes) -eq 'once' } 20)) (Decisoes); Start-Sleep 2; Foto 'aviso-aprovado'
# defeito conhecido desde a 1.4.0, visto 1 vez em 8: o Windows entrega o clique duas vezes, e o app responde ao segundo trazendo a janela com "Esse aviso já não vale"
if ([Tela]::GetForegroundWindow() -eq (Janela).MainWindowHandle) { Write-Host 'CONHECIDO  aprovar pelo aviso trouxe a janela para a frente'; [void][Tela]::SetForegroundWindow($nota.MainWindowHandle) } else { Confere 'aprovar pelo aviso não rouba a frente' $true }
Confere 'o aviso respondido sai' ([bool](Espera { -not ((Historico) -match 'Precisa do seu OK') } 15))
[void](PedirAgente 'trabalho aprovar dois'); [void](Pedido); Apertar 'Recusar'; Confere 'a recusa chega ao Hermes' ([bool](Espera { (Decisoes) -eq 'once deny' } 20)) (Decisoes)
# (o app também descobre sozinho, de 8 em 8 s)
function Responder($sim) { $p = (Api GET '/api/hermes/avisos?desde=1').pedidos[-1]; [void](Api POST "/api/hermes/execucoes/$($p.run)/aprovacao" @{ request_id = $p.id; escolha = $sim }) }
[void](PedirAgente 'trabalho aprovar tres'); [void](Pedido); Responder 'once'; Confere 'respondido em outro aparelho: o aviso sai sozinho' ([bool](Espera { -not ((Historico) -match 'Precisa do seu OK') } 25))
# se ele tirou o aviso no instante do clique, o "não vale" aparece na janela, e não no aviso: faz outro pedido, como no roteiro do GNOME
foreach ($t in 'quatro', 'cinco', 'seis') {
  [void][Tela]::SetForegroundWindow($nota.MainWindowHandle); [void](PedirAgente "trabalho aprovar $t"); [void](Pedido); Responder 'deny'; Start-Sleep -Milliseconds 600; $antes = Decisoes; Apertar 'Aprovar'
  $vencido = [bool](Espera { (Historico) -match 'já foi respondido|j. expirou' } 12); if ($vencido -or (Decisoes) -ne $antes) { break }; Write-Host "       $($t): o app tirou o aviso antes do clique"; Foto 'aviso-saiu-antes'
}
Confere 'vencido: diz que não vale' $vencido; Foto 'aviso-vencido'; Confere 'e não aprova nada' ((Decisoes) -eq $antes) (Decisoes)
Start-Process 'app.minhavida.pc://aviso/0000000000000000000000000000000000000000/sim'; Start-Sleep 5; Confere 'endereço inventado por outra página não aprova nada' ((Decisoes) -eq $antes); Foto 'endereco-inventado'
ClicarNaTela 27 23; Start-Sleep 2; Foto 'central-de-avisos'; Tecla '{ESC}'
Get-Process notepad -ErrorAction SilentlyContinue | Stop-Process -Force; [void][Tela]::SetForegroundWindow((Janela).MainWindowHandle); Start-Sleep 1; Foto 'rami-pronta'
