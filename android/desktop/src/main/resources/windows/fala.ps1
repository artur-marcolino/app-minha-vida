# Voz do Windows em portugues. Fica aberto: recebe uma frase por linha (base64 de UTF-8) e responde ok ao terminar de falar cada uma.
$ErrorActionPreference = 'Stop'
try {
  Add-Type -AssemblyName System.Speech
  $s = New-Object System.Speech.Synthesis.SpeechSynthesizer
  $v = $s.GetInstalledVoices() | Where-Object { $_.Enabled -and $_.VoiceInfo.Culture.TwoLetterISOLanguageName -eq 'pt' } | Sort-Object { $_.VoiceInfo.Culture.Name -ne 'pt-BR' } | Select-Object -First 1
  if (-not $v) { [Console]::Out.WriteLine('sem-voz'); exit 3 }
  $s.SelectVoice($v.VoiceInfo.Name)
  $s.Rate = [int]$env:MV_RITMO
  $s.SetOutputToDefaultAudioDevice()
  [Console]::Out.WriteLine('pronto')
  while ($null -ne ($l = [Console]::In.ReadLine())) {
    $s.Speak([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($l)))
    [Console]::Out.WriteLine('ok')
  }
} catch { [Console]::Error.WriteLine($_.Exception.ToString()); exit 1 }
