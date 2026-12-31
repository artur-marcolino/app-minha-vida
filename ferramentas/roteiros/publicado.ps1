# O caminho do dono numa versão nova: o instalador PUBLICADO ($env:MV_PUBLICADO), com conta e dados, vira este pelo botão de Ajustes, com coisa por enviar; o VR é provado nele; e a saída já pronta
# ($env:MV_SAIDA: a versão anterior com número maior, para o caso de a nova dar errado) entra por cima, também pelo botão. Quem traz os dois é windows-rapido.yml, com "publicado" em ATUAL. Na noite eles não vêm.
if (-not ($env:MV_PUBLICADO -and $env:MV_SAIDA)) { Write-Host '       sem o instalador publicado e o da saída: nada a provar aqui'; if ($Rapido) { Confere 'vieram o publicado e a saída' $false }; return }
. (Join-Path (Split-Path $PSScriptRoot) 'atualizar-pecas.ps1')
function Codigo { [regex]::Match((Cfg), 'mv\.codigo=(\d+)').Groups[1].Value }
function Nota($t) { Tecla '^4'; Start-Sleep 1; Tecla 'n'; Start-Sleep 1; Tecla $t; Tecla '{ENTER}'; Tecla 'escrita na prova'; Start-Sleep 2; Tecla '{ESC}' }
# a fila da Agenda sobe quando a Agenda abre (^2): sem isso, espera. O compromisso que ele escreve na caixa da Agenda; na conta do Google de mentira, quantos chegaram
function Marca($t) { Tecla '^2'; Start-Sleep 4; Clicar 780 768; Tecla "$t amanha 15h"; Start-Sleep 1; Tecla '{ENTER}'; Start-Sleep 2; Foto "agenda-$t"; Tecla '{ESC}' }
function NoGoogle($t) { @(([Text.Encoding]::UTF8.GetString((Invoke-WebRequest "$BASE/teste/google" -Method Post).RawContentStream.ToArray()) | ConvertFrom-Json -AsHashtable).eventos | Where-Object { $_.summary -eq $t }).Count }
function NaFila($t) { [bool](Select-String -SimpleMatch -Quiet $t (Join-Path $DADOS 'dados\agenda\agenda-fila.json') -ErrorAction SilentlyContinue) }
function ChegaUmaVez($t) { $veio = [bool](Espera { (NoGoogle $t) -ge 1 } 100); Start-Sleep 3; $veio -and (NoGoogle $t) -eq 1 }
function Ajustados { (Docs).docs.ajustes.items | ConvertTo-Json -Compress -Depth 9 }
$vNova = (Instalado).DisplayVersion; $cNova = Codigo; $marca = Join-Path $DADOS 'dados\marca-da-prova.txt'

Write-Host '== o que o dono tem hoje'
Set-TimeZone -Id 'E. South America Standard Time'; if (Janela) { Fechar }
$u = Start-Process msiexec -ArgumentList '/x', (Instalado).PSChildName, '/qn', '/norestart' -Wait -PassThru; [void](Espera { Remove-Item $DADOS -Recurse -Force -ErrorAction Stop; $true } 20); Confere 'a prova começa sem o programa e sem dados' ($u.ExitCode -eq 0 -and -not (Test-Path $PROGRAMA) -and -not (Test-Path $DADOS))
$i = Start-Process msiexec -ArgumentList '/i', "`"$env:MV_PUBLICADO`"", '/qn', '/norestart' -Wait -PassThru; $vDele = (Instalado).DisplayVersion; $cDele = Codigo; Confere "instalado o publicado, $vDele (código $cDele)" ($i.ExitCode -eq 0 -and [int]$cDele -lt [int]$cNova) "código $($i.ExitCode)"
Entrar 'publicado'; Cena 'teto=4100' 'vespera'; Nota 'Criada na publicada'; Confere 'uma nota chega ao servidor' (SobeUmaVez 'notes' 'Criada na publicada'); $conta0 = Conta; $guardado = Ajustados; Set-Content $marca 'fica'; Confere 'a conta já guarda um teto e a regra do VR' ($guardado -match '4100' -and (Tem 'vr' { $_.id -eq 'ajustes' -and $_.valor -eq 1800 }))

Write-Host '== a versão nova, pelo botão, com uma nota por enviar'
Publicar $Msi ([int]$cNova) $vNova; Tecla '^2'; Confere 'a Agenda abre com o Google' ([bool](Espera { Select-String -SimpleMatch -Quiet 'teste@local' (Join-Path $DADOS 'dados\agenda\agenda-google.json') } 25)); SoOInstalador; Nota 'Presa na atualizacao'; Marca 'zebra'; Confere 'o compromisso sem rede fica na fila' ((NaFila 'zebra') -and (NoGoogle 'zebra') -eq 0); Tecla '^,'; Start-Sleep 4; Foto 'publicado-ajustes'; Clicar 744 672; Start-Sleep 2; Foto 'publicado-atualizando'; Virou $vDele $vNova $cNova; Foto 'nova-sem-rede'
Confere 'abre na mesma conta, sem entrar de novo' ((Conta) -eq $conta0); Confere 'os dados do computador ficaram' ((Get-Content $marca) -eq 'fica'); Confere 'e a nota presa continua no disco' ([bool](Select-String -SimpleMatch -Quiet 'Presa na atualizacao' (Join-Path $DADOS 'dados\docs\notes.json') -ErrorAction SilentlyContinue))
Confere 'e o compromisso continua na fila, sem ter subido' ((NaFila 'zebra') -and (NoGoogle 'zebra') -eq 0)
RedeDeVolta; Confere 'a nota que faltava enviar sobe, uma vez' (SobeUmaVez 'notes' 'Presa na atualizacao'); Tecla '^2'; Confere 'e o compromisso chega ao Google, uma vez' (ChegaUmaVez 'zebra'); Confere 'e a de antes continua lá' ((Quantas 'notes' 'Criada na publicada') -eq 1); Confere 'o teto e o VR da conta ficaram como estavam' ((Ajustados) -eq $guardado -and (Tem 'vr' { $_.id -eq 'ajustes' -and $_.valor -eq 1800 })) (Ajustados)
Tecla '^,'; Start-Sleep 3; Foto 'nova-ajustes'; . (Join-Path $PSScriptRoot 'vr.ps1'); $caiu = CaiuEm; Fechar; SemErros 'na versão nova'

Write-Host '== a saída, pelo botão da nova'
Publicar $env:MV_SAIDA ([int]$env:MV_SAIDA_CODIGO) $env:MV_SAIDA_NOME; Abrir; SoOInstalador; Nota 'Presa na saida'; Marca 'girafa'; Confere 'o compromisso sem rede fica na fila' ((NaFila 'girafa') -and (NoGoogle 'girafa') -eq 0); Tecla '^,'; Start-Sleep 4; Foto 'saida-ajustes'; Clicar 744 672; Start-Sleep 2; Virou $vNova $env:MV_SAIDA_NOME $env:MV_SAIDA_CODIGO
Confere 'a saída abre na mesma conta' ((Conta) -eq $conta0); Confere 'com os dados do computador' ((Get-Content $marca) -eq 'fica'); RedeDeVolta; Confere 'a nota que faltava enviar sobe, uma vez' (SobeUmaVez 'notes' 'Presa na saida'); Tecla '^2'; Confere 'e o compromisso chega ao Google, uma vez' (ChegaUmaVez 'girafa')
Confere 'e o dia do VR marcado na nova continua gravado' ((CaiuEm) -eq $caiu -and $caiu -ne 'nenhum') (CaiuEm); Tecla '^3'; Start-Sleep 2; Clicar 517 33; Start-Sleep 1; Foto 'saida-vr'; Fechar; SemErros 'depois da saída'
