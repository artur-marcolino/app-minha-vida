# Uma cópia só do programa: abrir de novo traz a janela que já existe.
Write-Host '== uma cópia só'
[void][Tela]::ShowWindow((Janela).MainWindowHandle, 6); Start-Sleep 1; $eu = (Janela).Id
Start-Process $PROGRAMA; Start-Sleep 6
Confere 'abrir de novo não cria outra janela' (@(Get-Process 'Minha Vida' | Where-Object { $_.MainWindowHandle -ne 0 }).Count -eq 1 -and (Janela).Id -eq $eu)
Confere 'abrir de novo traz a janela minimizada' (-not [Tela]::IsIconic((Janela).MainWindowHandle)); Confere 'e ela fica na frente' ([Tela]::GetForegroundWindow() -eq (Janela).MainWindowHandle); Foto 'segunda-abertura'
