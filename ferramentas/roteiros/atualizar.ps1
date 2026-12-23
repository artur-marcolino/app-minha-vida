# Atualização pelo botão de Ajustes, de verdade: baixa, instala por cima, reabre e continua com a sessão. Precisa de -Novo. Deixa o programa fechado e na versão nova.
if (Janela) { Registro; Fechar }
Write-Host '== reabrir e atualizar pelo próprio app'
$apl = "$env:RUNNER_TEMP\mv-servidor\aplicativo"; New-Item -ItemType Directory -Force $apl | Out-Null; Copy-Item $Novo "$apl\novo.msi"
$v2 = [regex]::Match((Split-Path $Novo -Leaf), '\d+\.\d+\.\d+').Value
@{ codigo = 99; nome = $v2; arquivo = 'novo.msi'; tamanho = (Get-Item $Novo).Length; sha256 = (Get-FileHash $Novo).Hash.ToLower() } | ConvertTo-Json | Set-Content -Encoding utf8NoBOM "$apl\versao-windows.json"
Abrir; Foto 'reaberto'; Confere 'reabre com a sessão' (Select-String -Quiet '^t=dpapi' $sessao)
Tecla '^,'; Start-Sleep 3; Foto 'ajustes'; Clicar 640 510; Start-Sleep 2; Foto 'atualizando'
Confere "atualiza para $v2 sozinho" ([bool](Espera { (Instalado).DisplayVersion -eq $v2 } 120)) "ficou $((Instalado).DisplayVersion)"
Confere 'só uma instalação registrada' (@(Instalado).Count -eq 1)
Confere 'abre de novo depois de atualizar' ([bool](Espera { Janela } 60)); Start-Sleep 5; if (Janela) { Arrumar }; Foto 'atualizado'
Confere 'continua com a sessão depois de atualizar' (Select-String -Quiet '^t=dpapi' $sessao); Registro; Fechar
