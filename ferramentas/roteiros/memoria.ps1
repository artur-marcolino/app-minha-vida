# O app não pode engordar sem ninguém ver: usa o programa com o mouse numa janela grande, como o dono, e confere memória, linhas de execução e trabalho parado.
# Esta máquina não tem placa de vídeo, e o teto do cache não muda nada nela (medido): aqui ele é só conferido no pacote. Quem mede a placa é ferramentas/pc/memoria.py. Números em docs/nativo/MEMORIA-PC.md.
# Passou do limite? Primeira suspeita: animar "alpha" de algo do tamanho da tela, imagem no tamanho original ou o teto do cache fora do pacote. Só suba o limite com a medida nova escrita lá.
$MAX_RESERVADA = 620; $MAX_LINHAS = 75; $MAX_PARADO = 3 # MB, linhas, % de um núcleo. Medido aqui em 31/12/2026: 445 MB, 59 linhas e 0,5%
Write-Host '== memória'
function Medida($quando) { $p = Get-Process -Id (Janela).Id; $m = [pscustomobject]@{ reservada = [int]($p.PrivateMemorySize64 / 1MB); ram = [int]($p.WorkingSet64 / 1MB); linhas = $p.Threads.Count; cpu = $p.TotalProcessorTime.TotalSeconds }; Write-Host "       ${quando}: reservada $($m.reservada) MB, na RAM $($m.ram) MB, $($m.linhas) linhas"; $m }
function Girar($n) { for ($i = 0; $i -lt $n; $i++) { foreach ($y in 184, 228, 272, 316, 360, 458, 498, 538) { Clicar 88 $y }; Tecla '^b'; Tecla '^b'; Tecla '^k'; Tecla 'mer'; Tecla '{ESC}' } }
$cfg = @(Get-ChildItem (Join-Path (Split-Path $PROGRAMA) 'app') -Filter '*.cfg')[0].FullName; $texto = [IO.File]::ReadAllText($cfg)
Confere 'o instalador leva o teto do cache da placa' ($texto -match 'skiko\.gpu\.resourceCacheLimit=48M')
powershell.exe -NoProfile -Command 'Set-DisplayResolution -Width 1920 -Height 1080 -Force' 2>$null | Out-Null; Start-Sleep 2
foreach ($como in $(if ($env:MV_COMPARAR) { 'sem o teto', 'com o teto' } else { 'com o teto' })) {
  Fechar; [IO.File]::WriteAllText($cfg, $(if ($como -eq 'sem o teto') { $texto -replace '(?m)^.*(resourceCacheLimit|GCThreads).*\r?\n', '' } else { $texto }))
  Abrir; [void][Tela]::ShowWindow((Janela).MainWindowHandle, 3); Start-Sleep 4; [void](Medida "$como, aberto"); foreach ($v in 1..3) { Girar 4; $fim = Medida "$como, volta $v" }; Foto "memoria-$($como -replace ' ', '-')"
  Clicar 88 360; Start-Sleep 4; Foto "quieto-$($como -replace ' ', '-')" # sempre em Controle, sem campo com cursor: sem placa de vídeo, só o cursor piscando numa conversa levava a conta a 3,8%, igual em versões velhas e novas (02/01/2027)
  $a = Medida 'começa a esperar'; Start-Sleep 60; $b = Medida 'um minuto quieto'; $parado = [Math]::Round(($b.cpu - $a.cpu) / 60 * 100, 1); Write-Host "       parado: $parado% de um núcleo"
}
Confere "memória reservada até $MAX_RESERVADA MB" ($fim.reservada -le $MAX_RESERVADA) "$($fim.reservada) MB"
Confere "linhas de execução até $MAX_LINHAS" ($fim.linhas -le $MAX_LINHAS) $fim.linhas
Confere "quieto, gasta até $MAX_PARADO% de um núcleo" ($parado -le $MAX_PARADO) "$parado%"
[void][Tela]::ShowWindow((Janela).MainWindowHandle, 9); powershell.exe -NoProfile -Command 'Set-DisplayResolution -Width 1600 -Height 900 -Force' | Out-Null; Start-Sleep 2; Fechar; SemErros 'medindo a memória'; Abrir
