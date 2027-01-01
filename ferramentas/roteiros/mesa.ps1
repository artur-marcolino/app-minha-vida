# A Mesa e a caixa única no programa do Windows, com o mouse de verdade: abre nela, leva uma peça a outro lugar, Ctrl Z devolve, fala da peça apontada e o interruptor a desliga. Cada passo é conferido no servidor de demonstração.
Write-Host '== a Mesa'
function Faladas { $l = Invoke-RestMethod "$BASE/teste/hermes" -Method Post; $l.Count } # sem o @( ): em volta da chamada, ele conta a lista inteira como uma coisa só
function Mesa($q = '') { Invoke-RestMethod "$BASE/teste/mesa$q" -Method Post }
function Sossego { [void](Espera { (Invoke-RestMethod "$BASE/teste/sossego" -Method Post).livre } 30) }
function DaMesa($titulo) { (Mesa).pecas | Where-Object { $_.titulo -eq $titulo } | Select-Object -First 1 }
function Lugar($titulo) { $p = DaMesa $titulo; if (-not $p) { return $null }; foreach ($t in (Mesa).telas) { foreach ($l in ($t.lugares | ConvertFrom-Json)) { if ($l.id -eq $p.id) { return $l } } } }
# o canto de cima da peça na janela de 1366x820: menu recolhido (72), as margens e as colunas de MesaNoPc.kt
function Canto($titulo) { $l = Lugar $titulo; $vao = (1366 - 334 - 24 - 270 - 24 - 48) / 4; @([int](334 + $l.c * ($vao + 16)), [int](26 + $l.r * 76)) }
function Levar($x, $y, $dx, $dy) { $h = (Janela).MainWindowHandle; $q = { param($a, $b) $p = New-Object Tela+P; $p.x = $a; $p.y = $b; [void][Tela]::ClientToScreen($h, [ref]$p); [void][Tela]::SetCursorPos($p.x, $p.y) }
  & $q $x $y; Start-Sleep -Milliseconds 200; [Tela]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); foreach ($i in 1..12) { & $q ([int]($x + $dx * $i / 12)) ([int]($y + $dy * $i / 12)); Start-Sleep -Milliseconds 40 }; Start-Sleep -Milliseconds 500; Foto 'mesa-na-mao'; [Tela]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep 2 }
[void](Invoke-RestMethod "$BASE/teste/porta?v=1" -Method Post); [void](Mesa '?v=1'); $casa = Api POST '/api/hermes/conversas' @{ titulo = 'Casa' }; [void](Api PATCH "/api/hermes/conversas/$($casa.id)" @{ titulo = 'Casa' })
foreach ($fala in 'meus gastos do mês', 'os gastos de novembro, crie uma tarefa: comprar café') { [void](Invoke-RestMethod "$BASE/api/hermes/conversas/$($casa.id)/enviar" -Method Post -Headers @{ Cookie = $script:cookie; Origin = $BASE } -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes((@{ texto = $fala } | ConvertTo-Json)))); Sossego; Start-Sleep 1 }
Fechar; Abrir; Start-Sleep 4; Fechar; Abrir # na primeira abertura ele fica sabendo que a Mesa existe; é da segunda em diante que abre nela
Confere 'o programa abre na Mesa e arruma as peças' ([bool](Espera { Lugar 'Gastos do mês' } 25)); Start-Sleep 2; Foto 'mesa-abre'
$era = Lugar 'Gastos do mês' | ConvertTo-Json -Compress; $c = Canto 'Gastos do mês'; Levar ($c[0] + 90) ($c[1] + 26) 380 190; $foi = Lugar 'Gastos do mês' | ConvertTo-Json -Compress
Confere 'levar a peça com o mouse muda o lugar guardado' ($foi -ne $era) "$era"; Foto 'mesa-moveu'; Tecla '^z'; Start-Sleep 2; $volta_ = Lugar 'Gastos do mês'; $e = $era | ConvertFrom-Json; Confere 'Ctrl Z devolve' ($volta_.c -eq $e.c -and $volta_.r -eq $e.r) "$($volta_ | ConvertTo-Json -Compress)"
$falasAntes = (Faladas); $c = Canto 'Gastos do mês'; Clicar ($c[0] + 90) ($c[1] + 26); Tecla 'refaz isso, os gastos'; Foto 'mesa-apontada'; Tecla '{ENTER}'
Confere 'falar da peça apontada traz a versão nova dela, no mesmo lugar' ([bool](Espera { ((DaMesa 'Gastos do mês').conteudo | ConvertFrom-Json).v -eq 2 } 30)); Start-Sleep 2; Foto 'mesa-refeita'
Confere 'com uma mensagem só' ((Faladas) -eq $falasAntes + 1)
[void](Mesa '?v=0'); [void](Invoke-RestMethod "$BASE/teste/porta?v=0" -Method Post); Fechar; Abrir; Start-Sleep 4; Fechar; Abrir; Foto 'mesa-desligada'; SemErros 'na Mesa'
