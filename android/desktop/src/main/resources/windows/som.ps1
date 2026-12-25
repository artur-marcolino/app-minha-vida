# Audio de MV_DE (m4a, webm, ogg...) para WAV em MV_PARA, com os decodificadores do proprio Windows. Sem aspas duplas e sem acentos: ver Windows.kt
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Runtime.WindowsRuntime
$null = [Windows.Storage.StorageFile, Windows.Storage, ContentType = WindowsRuntime]
$null = [Windows.Media.Transcoding.MediaTranscoder, Windows.Media.Transcoding, ContentType = WindowsRuntime]
$null = [Windows.Media.Transcoding.PrepareTranscodeResult, Windows.Media.Transcoding, ContentType = WindowsRuntime]
$null = [Windows.Media.MediaProperties.MediaEncodingProfile, Windows.Media.MediaProperties, ContentType = WindowsRuntime]
$null = [Windows.Media.MediaProperties.AudioEncodingProperties, Windows.Media.MediaProperties, ContentType = WindowsRuntime]
$m = [System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object { $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.IsGenericMethod }
$op = $m | Where-Object { $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' } | Select-Object -First 1
$an = $m | Where-Object { $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncActionWithProgress`1' } | Select-Object -First 1
function Espera($x, [type]$t) { $k = $op.MakeGenericMethod($t).Invoke($null, @($x)); $k.Wait(); $k.Result }
try {
  $de = Espera ([Windows.Storage.StorageFile]::GetFileFromPathAsync($env:MV_DE)) ([Windows.Storage.StorageFile])
  $para = Espera ([Windows.Storage.StorageFile]::GetFileFromPathAsync($env:MV_PARA)) ([Windows.Storage.StorageFile])
  $perfil = [Windows.Media.MediaProperties.MediaEncodingProfile]::CreateWav([Windows.Media.MediaProperties.AudioEncodingQuality]::High)
  $perfil.Audio = [Windows.Media.MediaProperties.AudioEncodingProperties]::CreatePcm(44100, 1, 16)
  $r = Espera ((New-Object Windows.Media.Transcoding.MediaTranscoder).PrepareFileTranscodeAsync($de, $para, $perfil)) ([Windows.Media.Transcoding.PrepareTranscodeResult])
  if (-not $r.CanTranscode) { throw ('nao converte: ' + $r.FailureReason) }
  $an.MakeGenericMethod([double]).Invoke($null, @($r.TranscodeAsync())).Wait()
} catch { [Console]::Error.WriteLine($_.Exception.ToString()); exit 1 }
