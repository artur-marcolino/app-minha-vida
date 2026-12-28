# O que o instalador entrega ao Windows, comparado com contrato-windows.txt: para quem instala, por qual código se atualiza, atalhos, opções do programa e partes do Java.
# Mudou de propósito? Confira a diferença e atualize o .txt no mesmo commit. Chamado por prova-windows.ps1, logo depois de instalar, e por troca.ps1, com $aMaisNoContrato e $codigoCerto. A versão sai como V.
function Com($o, $nome, $como, $valores) { [object[]]$v = foreach ($x in $valores) { if ($x -is [int]) { [int]$x } else { [string]$x } }; if ($null -eq $valores) { $v = $null }; [System.__ComObject].InvokeMember($nome, [System.Reflection.BindingFlags]$como, $null, $o, $v) }
$instalador = New-Object -ComObject WindowsInstaller.Installer; $banco = Com $instalador 'OpenDatabase' 'InvokeMethod' @([string]$Msi, [int]0)
function Tabela($consulta, $n) {
  $v = Com $banco 'OpenView' 'InvokeMethod' @($consulta); [void](Com $v 'Execute' 'InvokeMethod' $null)
  while ($l = Com $v 'Fetch' 'InvokeMethod' $null) { $campos = for ($i = 1; $i -le $n; $i++) { Com $l 'StringData' 'GetProperty' @([int]$i) }; $campos -join ' | ' }
  [void](Com $v 'Close' 'InvokeMethod' $null)
}
$l = @(); $quais = 'ALLUSERS', 'MSIINSTALLPERUSER', 'UpgradeCode', 'ProductName', 'Manufacturer', 'ProductLanguage'
$props = @{}; Tabela 'SELECT Property, Value FROM Property' 2 | ForEach-Object { $k, $x = $_ -split ' \| ', 2; $props[$k] = $x }
foreach ($k in $quais) { $l += "instalador $k = $($props[$k])" }
$l += Tabela 'SELECT UpgradeCode, VersionMin, VersionMax, Attributes FROM Upgrade' 4 | ForEach-Object { "troca $_" } | Sort-Object
$l += Tabela 'SELECT Directory_, Name FROM Shortcut' 2 | ForEach-Object { "atalho $_" -replace 'dir[0-9a-f]{32}', 'pasta do menu' -replace '\| [^|]*\|', '| ' } | Sort-Object
$casca = New-Object -ComObject WScript.Shell
foreach ($a in @($menu) + @($mesa)) { if ($a) { $x = $casca.CreateShortcut($a.FullName); $l += "atalho $($a.Directory.Name)\$($a.Name) abre $($x.TargetPath) $($x.Arguments)" } }
$u = Instalado; $l += "Aplicativos instalados: $($u.DisplayName) de $($u.Publisher), em $(($u.PSParentPath -split '::')[-1])"
$l += Get-Content (Join-Path (Split-Path $PROGRAMA) 'app\Minha Vida.cfg') | Where-Object { $_ -match '^(app\.main|java-options)' } | ForEach-Object { "programa $_" } | Sort-Object
$l += 'java ' + (((Get-Content (Join-Path (Split-Path $PROGRAMA) 'runtime\release') | Select-String '^MODULES=').Line -replace '^MODULES=|"') -split ' ' | Sort-Object | Out-String).Trim().Replace("`r", '').Replace("`n", ' ')
$codigo = [regex]::Match(($l -join "`n"), 'mv\.codigo=(\d+)').Groups[1].Value
$l = $l | ForEach-Object { $_.Replace($v1, 'V').Replace($env:LOCALAPPDATA, '%LOCALAPPDATA%') -replace 'mv\.codigo=\d+', 'mv.codigo=N' }
$l | Set-Content -Encoding utf8NoBOM (Join-Path $Fotos 'contrato.txt')
$certo = Get-Content (Join-Path $PSScriptRoot 'contrato-windows.txt') -ErrorAction SilentlyContinue; $dif = @(Compare-Object @(@($certo) + @($aMaisNoContrato) | Where-Object { $_ }) @($l | Where-Object { $_ }))
$dif | ForEach-Object { Write-Host "       $(if ($_.SideIndicator -eq '=>') { 'agora ' } else { 'antes ' }) $($_.InputObject)" }; Confere 'o contrato do instalador com o Windows é o de sempre' ($dif.Count -eq 0)
$cel = [regex]::Match((Get-Content "$RAIZ\android\app\build.gradle.kts" -Raw), 'versionCode = \D*(\d+)').Groups[1].Value; if ($codigoCerto) { $cel = $codigoCerto }; if ($codigo -ne '99') { Confere 'o código da versão é o do celular' ($codigo -eq $cel) "$codigo e $cel" }
