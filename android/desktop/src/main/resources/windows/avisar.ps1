# Mostra ou tira um aviso do Windows (toast). Os valores chegam pelo ambiente; sem aspas duplas (Windows.powershell explica).
$ErrorActionPreference = 'Stop'
[void][Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime]
[void][Windows.UI.Notifications.ToastNotification, Windows.UI.Notifications, ContentType = WindowsRuntime]
[void][Windows.Data.Xml.Dom.XmlDocument, Windows.Data.Xml.Dom.XmlDocument, ContentType = WindowsRuntime]
$quem = $env:MV_ESQUEMA # app.minhavida.pc, ou .novo no app novo
if ($env:MV_ACAO -eq 'limpar') { [Windows.UI.Notifications.ToastNotificationManager]::History.Clear($quem); exit 0 }
if ($env:MV_ACAO -eq 'tirar') { [Windows.UI.Notifications.ToastNotificationManager]::History.Remove($env:MV_MARCA, 'mv', $quem); exit 0 }
# nome e icone do aviso, e o endereco que os botoes abrem: tudo so deste usuario
$k = 'HKCU:\Software\Classes\AppUserModelId\' + $quem
if (-not (Test-Path -LiteralPath $k)) { [void](New-Item -Path $k -Force) }
Set-ItemProperty -LiteralPath $k -Name DisplayName -Value $env:MV_NOME
Set-ItemProperty -LiteralPath $k -Name IconUri -Value $env:MV_ICONE
if ($env:MV_PROGRAMA) {
  $e = 'HKCU:\Software\Classes\' + $env:MV_ESQUEMA
  if (-not (Test-Path -LiteralPath ($e + '\shell\open\command'))) { [void](New-Item -Path ($e + '\shell\open\command') -Force) }
  Set-ItemProperty -LiteralPath $e -Name '(default)' -Value ('URL:' + $env:MV_NOME)
  Set-ItemProperty -LiteralPath $e -Name 'URL Protocol' -Value ''
  Set-ItemProperty -LiteralPath ($e + '\shell\open\command') -Name '(default)' -Value ([char]34 + $env:MV_PROGRAMA + [char]34 + ' ' + $env:MV_ANTES + ' ' + [char]34 + '%1' + [char]34)
}
$x = New-Object Windows.Data.Xml.Dom.XmlDocument
$x.LoadXml('<toast activationType=''protocol''><visual><binding template=''ToastGeneric''><text/><text/></binding></visual></toast>')
$t = $x.DocumentElement
$t.SetAttribute('launch', $env:MV_TOQUE + 'abrir')
$l = $x.GetElementsByTagName('text')
[void]$l.Item(0).AppendChild($x.CreateTextNode($env:MV_TITULO))
[void]$l.Item(1).AppendChild($x.CreateTextNode($env:MV_TEXTO))
if ($env:MV_BOTOES) {
  $t.SetAttribute('scenario', 'reminder') # fica na tela ate ele responder
  $as = $x.CreateElement('actions')
  foreach ($b in @(@('Aprovar', 'sim'), @('Recusar', 'nao'))) {
    $a = $x.CreateElement('action'); $a.SetAttribute('content', $b[0]); $a.SetAttribute('activationType', 'protocol'); $a.SetAttribute('arguments', $env:MV_TOQUE + $b[1]); [void]$as.AppendChild($a)
  }
  [void]$t.AppendChild($as)
}
$n = New-Object Windows.UI.Notifications.ToastNotification $x
$n.Tag = $env:MV_MARCA; $n.Group = 'mv'
$m = [Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier($quem)
$m.Show($n)
if ($m.Setting -ne 'Enabled') { Write-Output ('avisos desligados no Windows: ' + $m.Setting); exit 3 }
exit 0
