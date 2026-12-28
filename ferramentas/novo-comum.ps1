# Funções dos roteiros do app novo (novo.ps1 e troca.ps1), que o chamam no começo. Usam as peças de prova-windows.ps1.
# Cuidado: maiúscula e minúscula são a mesma coisa. Um parâmetro $nome esconde o $NOME do programa de tudo o que a função chama.
$latin1 = [Text.Encoding]::GetEncoding(28591)
function Trocar($a) { foreach ($k in $a.Keys) { Set-Variable -Scope Script -Name $k -Value $a[$k] } }
function Pref($k) { [regex]::Match([IO.File]::ReadAllText((Join-Path $DADOS 'dados\prefs.properties'), $latin1), "(?m)^$([regex]::Escape($k))=(.*?)\r?$").Groups[1].Value -replace '\\(.)', '$1' }
function Chegou($t) { [bool](Espera { (Invoke-RestMethod "$BASE/teste/hermes" -Method Post | ConvertTo-Json -Depth 20 -Compress) -match $t } 20) }
function Ajuste($id) { (Api GET "/api/controle/ajuste/$id").ajuste.valor }
function Vale($id, $v) { [bool](Espera { (Ajuste $id) -eq $v } 15) }
function Buscar($t) { Tecla '^k'; Tecla $t; Start-Sleep 1 }
function SemErros($quando) { $r = Get-Content (Join-Path $DADOS 'cache\registro.txt') -ErrorAction SilentlyContinue; Confere "sem erros no registro, $quando" (-not ($r -match '^E/|Exception')) (($r -match '^E/|Exception') -join ' ; ') }
function Endereco($q) { $x = Get-Item "HKCU:\Software\Classes\$q\shell\open\command" -ErrorAction SilentlyContinue; if ($x) { [string]$x.GetValue('') } else { '' } }
function Cena { node "$ROTEIROS\novo-cena.mjs" $BASE @args | Write-Host; Confere 'dados de exemplo no servidor' ($LASTEXITCODE -eq 0); [void](Invoke-RestMethod "$BASE/teste/agenda?v=1" -Method Post); Tecla '^r'; Start-Sleep 4 }
function Tem($modulo, [scriptblock]$qual) { [bool](Espera { (Docs).docs.$modulo.items | Where-Object $qual } 20) }
function Instalar($msi, $nome) { $i = Start-Process msiexec -ArgumentList '/i', "`"$msi`"", '/qn', '/norestart', '/l*v', "`"$Fotos\instalar-$nome.log`"" -Wait -PassThru; Confere "o instalador ($nome) termina sem erro" ($i.ExitCode -eq 0) "código $($i.ExitCode)" }
function Entrar($fase) {
  Abrir; Foto "$fase-entrar"; Clicar 683 409; $entrou = Espera { (Test-Path $sessaoNova) -and (Select-String -Quiet '^t=dpapi' $sessaoNova) } 45; Start-Sleep 3; Foto "$fase-depois-do-navegador"
  Confere 'login: navegador abre, volta e o novo entra, com a sessão cifrada' ([bool]$entrou); Confere 'e a janela vem para a frente' (NaFrente); Get-Process msedge, chrome, firefox -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue; Start-Sleep 1
  if (-not $entrou) { Arrumar; Clicar 683 520; Start-Sleep 4 }; Arrumar
}
function Menu($a, $b) { Join-Path $env:APPDATA "Microsoft\Windows\Start Menu\Programs\$a\$b.lnk" }
