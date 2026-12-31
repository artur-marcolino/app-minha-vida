# A entrada Painéis, no menu do computador: um clique leva ao navegador padrão, e sem resposta sai um aviso, nunca uma aba morta. O endereço painel.local só existe na casa do dono; aqui ele é escrito no arquivo de nomes desta máquina e tirado no fim.
Write-Host '== Painéis'
$nomes_ = "$env:SystemRoot\System32\drivers\etc\hosts"; $antes_ = [IO.File]::ReadAllText($nomes_); $visita = "$env:RUNNER_TEMP\painel.txt"; $js_ = "$env:RUNNER_TEMP\painel.cjs"
function Navegadores { @(Get-Process msedge, chrome, firefox -ErrorAction SilentlyContinue).Count }
Get-Process msedge, chrome, firefox -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue; Start-Sleep 2
Tecla '^1'; Start-Sleep 1; Clicar 88 404; Start-Sleep 1; Foto 'paineis-procurando'; Start-Sleep 6; Foto 'paineis-sem-resposta'; Confere 'sem a página no ar, nenhum navegador abre' ((Navegadores) -eq 0) "$(Navegadores) processos"
try {
  [IO.File]::WriteAllText($js_, "require('http').createServer((q, r) => { require('fs').appendFileSync(process.argv[2], q.method + ' ' + q.headers.host + ' ' + q.headers['user-agent'] + '\n'); r.setHeader('content-type', 'text/html; charset=utf-8'); r.end('<title>Painel da prova</title><h1>Painel da prova</h1>'); }).listen(8800)")
  $painel = Start-Process node -ArgumentList "`"$js_`"", "`"$visita`"" -PassThru -WindowStyle Hidden; [IO.File]::WriteAllText($nomes_, $antes_.TrimEnd() + "`r`n127.0.0.1 painel.local`r`n"); ipconfig /flushdns | Out-Null; Start-Sleep 12 # o Java guarda por 10 s que o nome não existia
  Clicar 88 404; Confere 'com a página no ar, o navegador do Windows a abre' ([bool](Espera { (Test-Path $visita) -and (Select-String -Quiet 'painel.local:8800 Mozilla/5.0.*(Chrome|Firefox|Edg)' $visita) } 40)) $(if (Test-Path $visita) { (Get-Content $visita) -join ' ; ' } else { 'ninguém pediu a página' }); Start-Sleep 3; Foto 'paineis-no-navegador'
} finally { [IO.File]::WriteAllText($nomes_, $antes_); if ($painel) { Stop-Process -Id $painel.Id -Force -ErrorAction SilentlyContinue }; Get-Process msedge, chrome, firefox -ErrorAction SilentlyContinue | Stop-Process -Force -ErrorAction SilentlyContinue; Start-Sleep 1; [void][Tela]::SetForegroundWindow((Janela).MainWindowHandle) }
SemErros 'nos painéis'
