# ==============================================================================
# VeraWatt - Script de Compilacao e Distribuicao Automatica de APK
# Compativel com Android Studio JBR, Gradle 9.8.0 e PowerShell 5.1/7+
# ==============================================================================

[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

$projectRoot = $PSScriptRoot
Set-Location $projectRoot

Write-Host "==================================================" -ForegroundColor Cyan
Write-Host " VeraWatt - Compilador Automatico de APK" -ForegroundColor Cyan
Write-Host "==================================================" -ForegroundColor Cyan

# 1. Detetar JDK / JBR do Android Studio
$jbrCandidates = @(
    $env:JAVA_HOME,
    "C:\Program Files\Android\Android Studio\jbr",
    "C:\Program Files\Android\Android Studio1\jbr",
    "C:\Program Files\Java\jdk-17",
    "C:\Program Files\Java\jdk-21"
)

$detectedJava = $null
foreach ($cand in $jbrCandidates) {
    if (![string]::IsNullOrWhiteSpace($cand) -and (Test-Path "$cand\bin\java.exe")) {
        $detectedJava = $cand
        break
    }
}

if (-not $detectedJava) {
    Write-Host "[ERRO] Nao foi possivel encontrar o Java / JBR do Android Studio." -ForegroundColor Red
    Write-Host "Certifique-se de que o Android Studio esta instalado em C:\Program Files\Android\Android Studio." -ForegroundColor Yellow
    exit 1
}

$env:JAVA_HOME = $detectedJava
Write-Host "[OK] Java SDK detetado: $detectedJava" -ForegroundColor Green

# 2. Ler versao do app/build.gradle.kts
$gradleKtsPath = Join-Path $projectRoot "app\build.gradle.kts"
$versionName = "0.6-Beta"
$versionCode = "6"

if (Test-Path $gradleKtsPath) {
    $content = Get-Content -Path $gradleKtsPath -Raw
    if ($content -match 'versionName\s*=\s*"([^"]+)"') {
        $versionName = $matches[1]
    }
    if ($content -match 'versionCode\s*=\s*([0-9]+)') {
        $versionCode = $matches[1]
    }
}

Write-Host "[INFO] Versao configurada: v$versionName (Build $versionCode)" -ForegroundColor Cyan
Write-Host "[INFO] A compilar APK Release assinado..." -ForegroundColor Yellow

# 3. Executar Gradle Release
$gradlew = Join-Path $projectRoot "gradlew.bat"
if (-not (Test-Path $gradlew)) {
    Write-Host "[ERRO] gradlew.bat nao encontrado na raiz do projeto." -ForegroundColor Red
    exit 1
}

& $gradlew assembleRelease --no-daemon
if ($LASTEXITCODE -ne 0) {
    Write-Host "`n[ERRO] A compilacao falhou com codigo de saida $LASTEXITCODE." -ForegroundColor Red
    exit $LASTEXITCODE
}

# 4. Localizar APK gerado
$builtApk = Join-Path $projectRoot "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $builtApk)) {
    Write-Host "[ERRO] APK nao encontrado em: $builtApk" -ForegroundColor Red
    exit 1
}

$apkItem = Get-Item $builtApk
$apkSizeMB = [math]::Round($apkItem.Length / 1MB, 2)
$finalApkName = "VeraWatt-v$versionName.apk"

Write-Host "`n==================================================" -ForegroundColor Green
Write-Host " Compilacao Concluida com Sucesso!" -ForegroundColor Green
Write-Host " Tamanho do APK: $apkSizeMB MB" -ForegroundColor Green
Write-Host "==================================================" -ForegroundColor Green

# 5. Distribuir APK para os destinos
$resolvedWebDir = (Resolve-Path "C:\xampp\htdocs\*Ano\VeraWatt\assets\App" -ErrorAction SilentlyContinue | Select-Object -First 1).Path

$destinos = @(
    [PSCustomObject]@{
        Nome = "Ambiente de Trabalho"
        Path = "C:\Users\Gustavo\Desktop\$finalApkName"
    }
)

if ($resolvedWebDir -and (Test-Path $resolvedWebDir)) {
    $destinos += [PSCustomObject]@{
        Nome = "Portal Web VeraWatt (XAMPP)"
        Path = (Join-Path $resolvedWebDir $finalApkName)
    }
}

$stoppStoreCandidates = @("E:\Stopp-Store", "D:\Stopp-Store", "G:\Stopp-Store")
foreach ($storePath in $stoppStoreCandidates) {
    if (Test-Path $storePath) {
        $destinos += [PSCustomObject]@{
            Nome = "Stopp Store ($storePath)"
            Path = (Join-Path $storePath $finalApkName)
        }
    }
}

foreach ($dest in $destinos) {
    $dir = Split-Path -Path $dest.Path -Parent
    if (Test-Path $dir) {
        try {
            Copy-Item -Path $builtApk -Destination $dest.Path -Force
            Write-Host "[COPIADO] $($dest.Nome) -> $($dest.Path)" -ForegroundColor Green
        } catch {
            Write-Host "[AVISO] Falha ao copiar para $($dest.Nome): $_" -ForegroundColor Yellow
        }
    } else {
        Write-Host "[IGNORADO] $($dest.Nome) (Diretoria nao encontrada: $dir)" -ForegroundColor DarkGray
    }
}

Write-Host "`nO APK v$versionName esta pronto para instalacao e partilha." -ForegroundColor Cyan
