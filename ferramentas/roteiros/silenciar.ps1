# Silenciar por 1 hora, em Ajustes: a janela de avisos mostra até que horas, fechar e abrir mantém, "Voltar a avisar" tira, e acaba sozinho.
# A tela é um desenho só: a janela de avisos é comparada ponto a ponto com ela mesma antes do silêncio, e o que vale é conferido no arquivo de preferências.
$prefs = Join-Path $DADOS 'dados\prefs.properties'
function Valor($n) { $l = Select-String "^silencio\.$n=(\d+)" $prefs; if ($l) { [long]$l.Matches[0].Groups[1].Value } else { 0 } }
function Agora { [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds() }
function JanelaDeAvisos {
  $p = New-Object Tela+P; $p.x = 545; $p.y = 104; [void][Tela]::ClientToScreen((Janela).MainWindowHandle, [ref]$p); [void][Tela]::SetCursorPos($p.x + 155, $p.y + 600); Start-Sleep -Milliseconds 400
  $i = New-Object System.Drawing.Bitmap 416, 120; $g = [System.Drawing.Graphics]::FromImage($i); $g.CopyFromScreen($p.x, $p.y, 0, 0, $i.Size); $g.Dispose(); $m = New-Object System.IO.MemoryStream; $i.Save($m, [System.Drawing.Imaging.ImageFormat]::Bmp); $i.Dispose()
  [BitConverter]::ToString([System.Security.Cryptography.SHA256]::HashData($m.ToArray()))
}
function EmAjustes { Clicar 45 58; Tecla '^,'; Start-Sleep 2 }

Write-Host '== silenciar por 1 hora'
EmAjustes; $livre = JanelaDeAvisos; Foto 'silencio-antes'; Confere 'começa sem silêncio' ((Valor 'ate') -eq 0)
$t = Agora; Clicar 650 203; Confere 'silenciar muda a janela de avisos' ([bool](Espera { (JanelaDeAvisos) -ne $livre } 5)); $quieto = JanelaDeAvisos; Foto 'silencio'
Confere 'vale por uma hora' ([bool](Espera { ((Valor 'ate') - $t) -ge 3600000 -and ((Valor 'ate') - $t) -lt 3605000 } 5)) ((Valor 'ate') - $t); $fim = Valor 'ate'
Fechar; Abrir; EmAjustes; Confere 'fechar e abrir mantém, com a mesma hora' ([bool](Espera { (JanelaDeAvisos) -eq $quieto } 5)); Confere 'e o fim não mudou' ((Valor 'ate') -eq $fim); Foto 'silencio-reaberto'
Clicar 640 235; Confere 'voltar a avisar tira' ([bool](Espera { (JanelaDeAvisos) -eq $livre } 5)); Confere 'e o silêncio acabou' ([bool](Espera { (Valor 'ate') -le (Agora) } 5)); Foto 'silencio-voltou'

Write-Host '== o silêncio acaba sozinho'
# sem esperar uma hora: o mesmo silêncio, começado há 59 min e tanto
Fechar; $fim = (Agora) + 45000; $l = (Get-Content $prefs -Raw) -replace '(?m)^silencio\.ate=\d+', "silencio.ate=$fim" -replace '(?m)^silencio\.de=\d+', "silencio.de=$($fim - 3600000)"; [System.IO.File]::WriteAllText($prefs, $l)
Abrir; EmAjustes; Confere 'quase no fim, ainda vale' ((JanelaDeAvisos) -ne $livre -and (Agora) -lt $fim); Confere 'acaba com a tela aberta' ([bool](Espera { (JanelaDeAvisos) -eq $livre } 60)); $a = (Agora) - $fim; Confere 'na hora certa' ($a -ge 0 -and $a -lt 6000) $a
