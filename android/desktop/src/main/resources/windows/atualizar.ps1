# Espera o programa fechar, instala a versao nova por cima e abre de novo. Os dados ficam noutra pasta e nao sao tocados.
$ErrorActionPreference = 'SilentlyContinue'
foreach ($p in $env:MV_ESPERAR.Split(',')) { Wait-Process -Id ([int]$p) -Timeout 40 }
$i = Start-Process -FilePath (Join-Path $env:SystemRoot 'System32\msiexec.exe') -ArgumentList @('/i', ([char]34 + $env:MV_MSI + [char]34), '/passive', '/norestart') -Wait -PassThru
Remove-Item -LiteralPath $env:MV_MSI
Start-Process -FilePath $env:MV_ABRIR
exit $i.ExitCode
