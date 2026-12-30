# O que os roteiros de atualização dividem (atualizar.ps1 e publicado.ps1): anunciar um instalador no servidor de demonstração, segurar os dados sem rede e esperar o programa virar outro. Fica fora de roteiros/ porque não é um roteiro.
$apl = "$env:RUNNER_TEMP\mv-servidor\aplicativo"; New-Item -ItemType Directory -Force $apl | Out-Null
# o que o servidor do dono anuncia, com os mesmos campos de publicar-windows.sh
function Publicar($arq, $cod, $ver, [switch]$estragado) { Remove-Item "$apl\*" -Force; Copy-Item $arq "$apl\minha-vida-$cod.msi"; $soma = (Get-FileHash $arq).Hash.ToLower(); if ($estragado) { $soma = '00000000' + $soma.Substring(8) }
  @{ codigo = $cod; nome = $ver; arquivo = "minha-vida-$cod.msi"; tamanho = (Get-Item $arq).Length; sha256 = $soma } | ConvertTo-Json | Set-Content -Encoding utf8NoBOM "$apl\versao-windows.json" }
function SoOInstalador { [void](Invoke-RestMethod "$BASE/teste/cair?ms=1800000&menos=instalador" -Method Post) } # os dados não passam, mas a versão nova ainda baixa
function RedeDeVolta { [void](Invoke-RestMethod "$BASE/teste/cair?ms=0" -Method Post) }
function Quantas($modulo, $titulo) { @((Docs).docs.$modulo.items | Where-Object { $_.title -eq $titulo }).Count }
function SobeUmaVez($modulo, $titulo) { $veio = [bool](Espera { (Quantas $modulo $titulo) -ge 1 } 100); Start-Sleep 3; $veio -and (Quantas $modulo $titulo) -eq 1 }
function Conta { (Select-String '^t=' (Join-Path $DADOS 'dados\sessao.properties')).Line }
function Cfg { Get-Content (Join-Path (Split-Path $PROGRAMA) 'app\Minha Vida.cfg') -Raw }
# Espera a instalação que o próprio programa começou: fecha, troca e abre de novo
function Virou($de, $para, $cod) {
  Confere "a $de vira $para pelo botão de Ajustes" ([bool](Espera { (Instalado).DisplayVersion -eq $para } 180)) "ficou $((Instalado).DisplayVersion)"
  Confere 'uma instalação só, com o mesmo nome' (@(Instalado).Count -eq 1); Confere 'abre sozinho depois' ([bool](Espera { Janela } 90)); Start-Sleep 7; if (-not (Janela)) { SemJanela 'nao-reabriu' 'o programa não voltou depois de atualizar' }; Arrumar
  Confere "é mesmo o código $cod" ((Cfg) -match "mv\.codigo=$cod\s"); Confere 'o instalador baixado não fica no disco' ([bool](Espera { -not (Test-Path (Join-Path $DADOS 'cache\atualizacao\*.msi')) } 30))
}
