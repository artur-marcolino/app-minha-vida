# Voz do Windows em portugues. Fica aberto: recebe uma frase por linha (base64 de UTF-8) e responde ok ao terminar de falar cada uma.
# Ha dois lugares com vozes: o antigo (SAPI) e o novo, onde caem as que o dono adiciona em Configuracoes. Vale o que tiver portugues.
# So nos testes: MV_FALA grava a fala num arquivo em vez de tocar, MV_LINGUA troca a lingua e MV_NOVAS pula as vozes antigas.
$ErrorActionPreference = 'Stop'
function Escolher($vozes, $lingua) { $vozes | Where-Object { (& $lingua $_) -like $pre } | Sort-Object { (& $lingua $_) -ne 'pt-BR' } | Select-Object -First 1 }
try {
  $ritmo = [int]$env:MV_RITMO; $pre = if ($env:MV_LINGUA) { $env:MV_LINGUA + '*' } else { 'pt*' }
  Add-Type -AssemblyName System.Speech
  $s = New-Object System.Speech.Synthesis.SpeechSynthesizer
  $v = Escolher ($s.GetInstalledVoices() | Where-Object { $_.Enabled -and -not $env:MV_NOVAS }) { param($x) $x.VoiceInfo.Culture.Name }
  if ($v) {
    $s.SelectVoice($v.VoiceInfo.Name); $s.Rate = $ritmo
    if ($env:MV_FALA) { $s.SetOutputToWaveFile($env:MV_FALA) } else { $s.SetOutputToDefaultAudioDevice() }
    $dizer = { param($t) $s.Speak($t) }
  } else {
    Add-Type -AssemblyName System.Runtime.WindowsRuntime
    $null = [Windows.Media.SpeechSynthesis.SpeechSynthesizer, Windows.Media.SpeechSynthesis, ContentType = WindowsRuntime]
    $null = [Windows.Media.SpeechSynthesis.SpeechSynthesisStream, Windows.Media.SpeechSynthesis, ContentType = WindowsRuntime]
    $n = New-Object Windows.Media.SpeechSynthesis.SpeechSynthesizer
    $v = Escolher ([Windows.Media.SpeechSynthesis.SpeechSynthesizer]::AllVoices) { param($x) $x.Language }
    if (-not $v) { [Console]::Out.WriteLine('sem-voz'); exit 3 }
    $n.Voice = $v; try { $n.Options.SpeakingRate = 1 + $ritmo / 10 } catch {}
    $tarefa = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.IsGenericMethod -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
    $dizer = { param($t)
      $k = $tarefa.MakeGenericMethod([Windows.Media.SpeechSynthesis.SpeechSynthesisStream]).Invoke($null, @($n.SynthesizeTextToStreamAsync($t))); $k.Wait()
      $m = New-Object IO.MemoryStream; [IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($k.Result).CopyTo($m); $m.Position = 0
      if ($env:MV_FALA) { [IO.File]::WriteAllBytes($env:MV_FALA, $m.ToArray()) } else { (New-Object System.Media.SoundPlayer $m).PlaySync() }
    }
  }
  [Console]::Out.WriteLine('pronto')
  while ($null -ne ($l = [Console]::In.ReadLine())) {
    & $dizer ([Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($l)))
    [Console]::Out.WriteLine('ok')
  }
  $s.Dispose()
} catch { [Console]::Error.WriteLine($_.Exception.ToString()); exit 1 }
