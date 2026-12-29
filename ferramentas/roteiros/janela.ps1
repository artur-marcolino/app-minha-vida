# Uma cópia só do programa: abrir de novo traz a janela que já existe. E ela não pode abrir num monitor que não está mais ligado.
Write-Host '== uma cópia só'
[void][Tela]::ShowWindow((Janela).MainWindowHandle, 6); Start-Sleep 1; $eu = (Janela).Id
Start-Process $PROGRAMA; Start-Sleep 6
Confere 'abrir de novo não cria outra janela' (@(Get-Process 'Minha Vida' | Where-Object { $_.MainWindowHandle -ne 0 }).Count -eq 1 -and (Janela).Id -eq $eu)
Confere 'abrir de novo traz a janela minimizada' (-not [Tela]::IsIconic((Janela).MainWindowHandle)); Confere 'e ela fica na frente' ([Tela]::GetForegroundWindow() -eq (Janela).MainWindowHandle); Foto 'segunda-abertura'

Write-Host '== a janela abre num monitor que existe'
$prefs = Join-Path $DADOS 'dados\prefs.properties'; Fechar
foreach ($escala in '', '1.25') { # 1.25 = o Windows com escala de 125%, pedida ao programa, porque esta máquina só a troca saindo da conta
  $t = [IO.File]::ReadAllText($prefs, $latin1) -replace '(?m)^pc\.(x|y|l|a|max)=.*\r?\n', ''; [IO.File]::WriteAllText($prefs, $t.TrimEnd() + "`npc.x=5200`npc.y=2100`npc.l=1300`npc.a=780`npc.max=false`n", $latin1)
  if ($escala) { $env:JAVA_TOOL_OPTIONS = "-Dsun.java2d.uiScale=$escala" }
  Start-Process $PROGRAMA; $j = Espera { Janela } 60; Start-Sleep 6; $w = New-Object Tela+R; [void][Tela]::GetWindowRect($j.MainWindowHandle, [ref]$w); $b = TelaToda
  Confere "inteira dentro da tela, escala $(if ($escala) { $escala } else { '1' })" ($w.l -ge $b.Left - 10 -and $w.t -ge $b.Top - 10 -and $w.r -le $b.Right + 10 -and $w.b -le $b.Bottom + 10 -and $w.r - $w.l -gt 900) "janela $($w.l),$($w.t),$($w.r),$($w.b); tela $b"; Foto "monitor-que-saiu$escala"
  if ($escala) { [void][Tela]::ShowWindow($j.MainWindowHandle, 3); Start-Sleep 3; Foto 'escala-125'; [void][Tela]::ShowWindow($j.MainWindowHandle, 9); Start-Sleep 1 }
  Remove-Item Env:JAVA_TOOL_OPTIONS -ErrorAction SilentlyContinue; Fechar
}
Abrir
