# A Mesa do computador no programa do Windows, com o mouse de verdade do sistema e a cena da maquete aprovada (cena_mesa_pc.mjs, na frente do servidor de demonstração): abre nela, um clique abre e outro recolhe a peça,
# arrastar muda a ordem, Ctrl Z devolve, a roda marca a resposta como lida e a caixa manda a fala. Cada passo é conferido no que o programa mandou guardar. Os gestos todos, nas três larguras: ferramentas/pc/mesa.py
Write-Host '== a Mesa'
# o meio de cada peça da coluna, na janela de 1366x820: a mesa começa embaixo de "Espera você" e dos quatro ícones
$PECAS = @{ gasto = @(1100, 408); audios = @(1100, 520); carro = @(1100, 632); fichamento = @(1100, 740) }
$URL_DA_CENA = 'http://127.0.0.1:8791'
function EstadoDaCena { Invoke-RestMethod "$URL_DA_CENA/cena/estado" }
function Ordem { (@((EstadoDaCena).lugares | Where-Object { $_.on -ne $false } | Sort-Object o | ForEach-Object id) -join ',') }
function NoPonto($x, $y) { $p = New-Object Tela+P; $p.x = [int]$x; $p.y = [int]$y; [void][Tela]::ClientToScreen((Janela).MainWindowHandle, [ref]$p); [void][Tela]::SetCursorPos($p.x, $p.y) }
function Levar($a, $b) { NoPonto $a[0] $a[1]; Start-Sleep -Milliseconds 250; [Tela]::mouse_event(2, 0, 0, 0, [UIntPtr]::Zero); foreach ($i in 1..14) { NoPonto ($a[0] + ($b[0] - $a[0]) * $i / 14) ($a[1] + ($b[1] - $a[1]) * $i / 14); Start-Sleep -Milliseconds 40 }; Start-Sleep -Milliseconds 500; Foto 'mesa-na-mao'; [Tela]::mouse_event(4, 0, 0, 0, [UIntPtr]::Zero); Start-Sleep 2 }
# a cor no meio de uma linha do centro da peça: fechada, o lugar de baixo é de outra peça; aberta, é a tabela
function Pontos { $p = New-Object Tela+P; $p.x = 850; $p.y = 470; [void][Tela]::ClientToScreen((Janela).MainWindowHandle, [ref]$p); $i = New-Object System.Drawing.Bitmap 480, 220; $g = [System.Drawing.Graphics]::FromImage($i); $g.CopyFromScreen($p.x, $p.y, 0, 0, $i.Size); $g.Dispose(); $s = foreach ($y in 0..54) { foreach ($x in 0..47) { $i.GetPixel($x * 10, $y * 4).ToArgb() } }; $i.Dispose(); $s -join ' ' }
[void](Invoke-RestMethod "$BASE/teste/porta?v=1" -Method Post); [void](Invoke-RestMethod "$BASE/teste/mesa?v=1" -Method Post)
$noDaCena = Start-Process node -ArgumentList "`"$PSScriptRoot\cena_mesa_pc.mjs`"", 8791, $PORTA -PassThru -WindowStyle Hidden; Confere 'a cena da maquete no ar' ([bool](Espera { (EstadoDaCena).pecas } 30)); [void](Invoke-RestMethod "$URL_DA_CENA/cena?nome=cheia&muitas=20")
if (Janela) { Fechar }; $env:MV_TESTE = $URL_DA_CENA; Abrir; Start-Sleep 4; Fechar; Abrir; Start-Sleep 10 # na primeira abertura ele fica sabendo que a Mesa existe; é da segunda em diante que abre nela
Foto 'mesa-abre'; $fechada = Pontos; Clicar $PECAS.gasto[0] $PECAS.gasto[1]; Start-Sleep 1; Foto 'mesa-aberta'; $aberta = Pontos; Clicar $PECAS.gasto[0] $PECAS.gasto[1]; Start-Sleep 1; $denovo = Pontos
Confere 'um clique abre a peça' ($aberta -ne $fechada); Confere 'outro, sem mexer o mouse, recolhe' ($denovo -ne $aberta); Foto 'mesa-recolhida'
$era = Ordem; Levar $PECAS.fichamento @(889, 370); Confere 'arrastar muda a ordem, e ela fica guardada' ([bool](Espera { (Ordem).StartsWith('pc_r7') } 12)) "$era -> $(Ordem)"; Foto 'mesa-moveu'
Tecla '^z'; Confere 'Ctrl Z devolve' ([bool](Espera { (Ordem) -eq $era } 12)) "$era -> $(Ordem)"
NoPonto 450 400; foreach ($i in 1..30) { [Tela]::mouse_event(0x800, 0, 0, [uint32]4294967176, [UIntPtr]::Zero); Start-Sleep -Milliseconds 120 }; Confere 'a roda leva até o fim e a resposta fica como lida' ([bool](Espera { @((EstadoDaCena).marcas | Where-Object { $_.vista }).Count -gt 0 } 12)); Foto 'mesa-fim'
Clicar 420 768; Tecla 'como foi meu dia'; Tecla '{ENTER}'; Confere 'a fala escrita na Mesa chega' (Chegou 'como foi meu dia'); Start-Sleep 2; Foto 'mesa-fala'
SemErros 'na Mesa'; Fechar; $env:MV_TESTE = $BASE; [void](Invoke-RestMethod "$BASE/teste/mesa?v=0" -Method Post); [void](Invoke-RestMethod "$BASE/teste/porta?v=0" -Method Post); Abrir; Start-Sleep 4; Fechar; Abrir; Foto 'mesa-desligada'; Stop-Process -Id $noDaCena.Id -Force -ErrorAction SilentlyContinue
