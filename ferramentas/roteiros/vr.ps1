# A recarga do VR que caiu antes do dia da regra: hoje, ou ontem e ele só viu agora. Finanças, VR, "Próxima recarga", "Um dia antes", Guardar. Cada passo é conferido no servidor de demonstração.
# A cena manda o VR cair amanhã, em qualquer dia do ano. Os cliques são em pontos da janela de 1366x820; o mesmo percurso no Linux: publicado.pc.sh.
function Dia($n) { [DateTime]::UtcNow.AddHours(-3).AddDays($n).ToString('yyyy-MM-dd') } # o dia dele, seja qual for o fuso da máquina
function RegraDoVr { (Docs).docs.vr.items | Where-Object { $_.id -eq 'ajustes' } }
function CaiuEm { $d = (RegraDoVr).datas; if ($d -and @($d.PSObject.Properties).Count) { [string]@($d.PSObject.Properties)[0].Value } else { 'nenhum' } }
function AbrirRecarga { Tecla '^3'; Start-Sleep 2; Clicar 517 33; Start-Sleep 1; $p = New-Object Tela+P; $p.x = 683; $p.y = 500; [void][Tela]::ClientToScreen((Janela).MainWindowHandle, [ref]$p); [void][Tela]::SetCursorPos($p.x, $p.y)
  foreach ($i in 1..40) { [Tela]::mouse_event(0x0800, 0, 0, 4294967176, [UIntPtr]::Zero); Start-Sleep -Milliseconds 40 }; Start-Sleep 1; Clicar 820 560; Start-Sleep 1 } # até o fim da página, onde a linha da próxima recarga fica sempre no mesmo lugar
function Marcar($vezes, $retrato) { AbrirRecarga; Clicar 533 483; for ($i = 2; $i -le $vezes; $i++) { Clicar 533 460 }; Foto "vr-$retrato"; Clicar 683 534; Start-Sleep 2 } # com o dia mudado a folha ganha "Voltar ao dia da regra" e sobe 23 pontos

Write-Host '== VR: a recarga que caiu antes do dia da regra'
Cena 'vespera'; $regra = (RegraDoVr).recarga; Confere 'a prova começa sem nenhum dia corrigido' ((CaiuEm) -eq 'nenhum') (CaiuEm)
Marcar 1 'caiu-hoje'; Confere 'caiu hoje: um toque em "Um dia antes" e Guardar gravam o dia de hoje' ([bool](Espera { (CaiuEm) -eq (Dia 0) } 15)) (CaiuEm); Confere 'e a regra continua a mesma' ((RegraDoVr).recarga -eq $regra); Tecla '{HOME}'; Foto 'vr-ciclo-novo'
Tecla '^z'; Confere 'Ctrl Z desfaz' ([bool](Espera { (CaiuEm) -eq 'nenhum' } 15)) (CaiuEm)
Marcar 2 'caiu-ontem'; Confere 'caiu ontem, um dia que já passou: também grava' ([bool](Espera { (CaiuEm) -eq (Dia -1) } 15)) (CaiuEm)
