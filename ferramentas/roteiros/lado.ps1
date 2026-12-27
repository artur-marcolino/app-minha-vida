# Conversas lado a lado: abrir ao lado, escrever em cada uma, puxar a divisa, fechar e reabrir com a mesma arrumação. E a janela, que não pode abrir num monitor que não está mais ligado.
Write-Host '== conversas lado a lado'
$prefs = Join-Path $DADOS 'dados\prefs.properties'; $latin = [Text.Encoding]::GetEncoding(28591)
function Recebeu($t) { [bool](Espera { (Invoke-RestMethod "$BASE/teste/hermes" -Method Post | ConvertTo-Json -Depth 20 -Compress) -match $t } 20) }
function Arrumacao { [regex]::Match([IO.File]::ReadAllText($prefs, $latin), '(?m)^pc\.conversas=(.*?)\r?$').Groups[1].Value -replace '\\(.)', '$1' }
function Vagas { @((Arrumacao | ConvertFrom-Json).vagas) }
function Arrastar($x, $y, $dx) {
  $p = New-Object Tela+P; $p.x = $x; $p.y = $y; [void][Tela]::ClientToScreen((Janela).MainWindowHandle, [ref]$p); [void][Tela]::SetCursorPos($p.x, $p.y); Start-Sleep -Milliseconds 300; [Tela]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero)
  foreach ($i in 1..6) { Start-Sleep -Milliseconds 90; [void][Tela]::SetCursorPos($p.x + $dx * $i / 6, $p.y) }; Start-Sleep -Milliseconds 90; [Tela]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep 1
}
Clicar 45 58; Tecla '^2'; Start-Sleep 3; Tecla 'primeira do lado'; Tecla '{ENTER}'; Confere 'a primeira conversa envia' (Recebeu 'primeira do lado')
Clicar 866 795; Confere 'Abrir ao lado põe outra na tela' ([bool](Espera { (Vagas).Count -eq 2 } 10)); Tecla 'segunda do lado'; Tecla '{ENTER}'; Confere 'o que foi escrito foi para a segunda' (Recebeu 'segunda do lado'); Start-Sleep 5; Foto 'lado-a-lado'
Arrastar 731 400 70; $v = Vagas; Confere 'puxar a divisa muda a largura' ([bool]($v.Count -eq 2 -and [math]::Abs($v[0].peso - $v[1].peso) -gt .05)) (Arrumacao)
$antes = Arrumacao; Fechar; Abrir; Clicar 45 58; Tecla '^2'; Start-Sleep 4; Confere 'reabre com a mesma arrumação' ((Arrumacao) -eq $antes) "$antes / $(Arrumacao)"; Foto 'lado-reaberto'
Tecla 'depois de reabrir'; Tecla '{ENTER}'; Confere 'e dá para escrever na hora' (Recebeu 'depois de reabrir'); Fechar

Write-Host '== a janela abre num monitor que existe'
foreach ($escala in '', '1.25') { # 1.25 = o Windows com escala de 125%, pedida ao programa, porque esta máquina só a troca saindo da conta
  $t = [IO.File]::ReadAllText($prefs, $latin) -replace '(?m)^pc\.(x|y|l|a|max)=.*\r?\n', ''; [IO.File]::WriteAllText($prefs, $t.TrimEnd() + "`npc.x=5200`npc.y=2100`npc.l=1300`npc.a=780`npc.max=false`n", $latin)
  if ($escala) { $env:JAVA_TOOL_OPTIONS = "-Dsun.java2d.uiScale=$escala" }
  Start-Process $PROGRAMA; $j = Espera { Janela } 60; Start-Sleep 6; $w = New-Object Tela+R; [void][Tela]::GetWindowRect($j.MainWindowHandle, [ref]$w); $b = [System.Windows.Forms.Screen]::PrimaryScreen.WorkingArea
  Confere "inteira dentro da tela, escala $(if ($escala) { $escala } else { '1' })" ($w.l -ge $b.Left - 10 -and $w.t -ge $b.Top - 10 -and $w.r -le $b.Right + 10 -and $w.b -le $b.Bottom + 10 -and $w.r - $w.l -gt 900) "janela $($w.l),$($w.t),$($w.r),$($w.b); tela $b"; Foto "monitor-que-saiu$escala"
  if ($escala) { [void][Tela]::ShowWindow($j.MainWindowHandle, 3); Start-Sleep 2; Tecla '^2'; Start-Sleep 3; Foto 'lado-escala-125'; [void][Tela]::ShowWindow($j.MainWindowHandle, 9); Start-Sleep 1 }
  Remove-Item Env:JAVA_TOOL_OPTIONS -ErrorAction SilentlyContinue; Fechar
}
Abrir
