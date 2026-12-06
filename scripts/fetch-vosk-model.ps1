# Скачивает русскую модель Vosk и кладёт её в assets Android-проекта.
# Использование: powershell -ExecutionPolicy Bypass -File .\scripts\fetch-vosk-model.ps1
$ErrorActionPreference = 'Stop'

$root = Split-Path -Parent $PSScriptRoot
$zip = Join-Path $root 'tools\vosk-model-ru.zip'
$tmp = Join-Path $root 'tools\vosk-extract'
$dest = Join-Path $root 'android\app\src\main\assets\vosk-model-ru'
$url = 'https://alphacephei.com/vosk/models/vosk-model-small-ru-0.22.zip'

New-Item -ItemType Directory -Path (Split-Path -Parent $zip) -Force | Out-Null
if (-not (Test-Path $zip)) {
    Write-Host "Скачиваю модель (~46 МБ)…"
    Invoke-WebRequest -UseBasicParsing -Uri $url -OutFile $zip
}

if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
Expand-Archive -Path $zip -DestinationPath $tmp -Force

if (Test-Path $dest) { Remove-Item $dest -Recurse -Force }
New-Item -ItemType Directory -Path $dest -Force | Out-Null
Copy-Item (Join-Path $tmp 'vosk-model-small-ru-0.22\*') $dest -Recurse -Force
Remove-Item $tmp -Recurse -Force

# Vosk использует файл uuid, чтобы понимать, что модель в кэше актуальна.
Set-Content -Path (Join-Path $dest 'uuid') -Value 'vosk-model-small-ru-0.22' -Encoding ASCII -NoNewline

$size = (Get-ChildItem $dest -Recurse -File | Measure-Object Length -Sum).Sum / 1MB
Write-Host ("Модель готова: {0:N1} МБ → {1}" -f $size, $dest)
