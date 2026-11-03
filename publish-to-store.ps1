# Script de Publicacao Local 1-Click: Vera Watt -> Stopp Store
# Delega para o motor unificado compilar_apk.ps1

$scriptPath = Join-Path $PSScriptRoot "compilar_apk.ps1"
& powershell.exe -NoProfile -ExecutionPolicy Bypass -File $scriptPath
