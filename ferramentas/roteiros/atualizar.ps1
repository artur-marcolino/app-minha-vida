# Atualização pelo botão de Ajustes, de verdade: baixa, instala por cima, reabre e continua com a sessão. Precisa de -Novo. Deixa o programa fechado e na versão nova.
# (o botão está em SOBRE.TXT, na coluna da esquerda desde que a janela de avisos ganhou o silêncio)
if (Janela) { Registro; Fechar }
Write-Host '== reabrir e atualizar pelo próprio app'
$apl = "$env:RUNNER_TEMP\mv-servidor\aplicativo"; New-Item -ItemType Directory -Force $apl | Out-Null; Copy-Item $Novo "$apl\novo.msi"
$v2 = [regex]::Match((Split-Path $Novo -Leaf), '\d+\.\d+\.\d+').Value
@{ codigo = 99; nome = $v2; arquivo = 'novo.msi'; tamanho = (Get-Item $Novo).Length; sha256 = (Get-FileHash $Novo).Hash.ToLower() } | ConvertTo-Json | Set-Content -Encoding utf8NoBOM "$apl\versao-windows.json"
# primeiro, um arquivo que não é o anunciado: tem de recusar e continuar aberto
$certo = Get-Content "$apl\versao-windows.json" -Raw; $certo -replace '"sha256": "[0-9a-f]{8}', '"sha256": "00000000' | Set-Content -Encoding utf8NoBOM "$apl\versao-windows.json"; $vAntes = (Instalado).DisplayVersion
Abrir; Tecla '^,'; Start-Sleep 3; Clicar 200 510; Start-Sleep 25; Foto 'arquivo-errado'; Confere 'recusa um instalador trocado' ((Instalado).DisplayVersion -eq $vAntes -and [bool](Janela)); if (Janela) { Fechar }
$certo | Set-Content -Encoding utf8NoBOM "$apl\versao-windows.json"
Abrir; Foto 'reaberto'; Confere 'reabre com a sessão' (Select-String -Quiet '^t=dpapi' $sessao)
Tecla '^,'; Start-Sleep 3; Foto 'ajustes'; Clicar 200 510; Start-Sleep 2; Foto 'atualizando'
Confere "atualiza para $v2 sozinho" ([bool](Espera { (Instalado).DisplayVersion -eq $v2 } 120)) "ficou $((Instalado).DisplayVersion)"
Confere 'o instalador baixado não fica no disco' ([bool](Espera { -not (Test-Path (Join-Path $DADOS 'cache\atualizacao\*.msi')) } 30)); Confere 'só uma instalação registrada' (@(Instalado).Count -eq 1)
Confere 'abre de novo depois de atualizar' ([bool](Espera { Janela } 60)); Start-Sleep 5; if (Janela) { Arrumar }; Foto 'atualizado'
Confere 'continua com a sessão depois de atualizar' (Select-String -Quiet '^t=dpapi' $sessao); Registro; Fechar
