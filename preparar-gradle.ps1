$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$temp = Join-Path $env:TEMP ('alerta-gradle-' + [guid]::NewGuid().ToString())
New-Item -ItemType Directory -Path $temp | Out-Null
try {
  $zip = Join-Path $temp 'gradle.zip'
  Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-8.9-bin.zip' -OutFile $zip
  Expand-Archive $zip -DestinationPath $temp
  $project = Join-Path $temp 'wrapper-project'
  New-Item -ItemType Directory -Path $project | Out-Null
  Set-Content (Join-Path $project 'settings.gradle') "rootProject.name = 'wrapper-project'"
  & (Join-Path $temp 'gradle-8.9\bin\gradle.bat') -p $project wrapper --gradle-version 8.9 --distribution-type bin
  if ($LASTEXITCODE -ne 0) { throw 'No se pudo generar Gradle Wrapper' }
  Copy-Item (Join-Path $project 'gradlew*') $root -Force
  Copy-Item (Join-Path $project 'gradle\wrapper\gradle-wrapper.jar') (Join-Path $root 'gradle\wrapper') -Force
  Write-Host 'Gradle Wrapper generado. Abre el proyecto en Android Studio.'
} finally { Remove-Item $temp -Recurse -Force -ErrorAction SilentlyContinue }
