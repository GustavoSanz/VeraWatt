# Script de Publicacao Local 1-Click: Vera Watt -> Stopp Store
# Strictly Zero Emojis Compliance

$ErrorActionPreference = "Stop"

Write-Host "=== Vera Watt -> Stopp Store Publisher ===" -ForegroundColor Cyan

$VeraWattDir = "C:\Users\Gustavo\Desktop\VeraWatt"
$StoppStoreDir = "E:\Stopp-Store"
$BuildGradle = Join-Path $VeraWattDir "app\build.gradle.kts"

if (-not (Test-Path $BuildGradle)) {
    Write-Error "Ficheiro app/build.gradle.kts nao encontrado em $BuildGradle"
}

# 1. Extrair Versao
$Content = Get-Content $BuildGradle -Raw
if ($Content -match 'versionCode\s*=\s*([0-9]+)') {
    $VersionCode = [int]$Matches[1]
} else {
    $VersionCode = 1
}

if ($Content -match 'versionName\s*=\s*"([^"]+)"') {
    $VersionName = $Matches[1]
} else {
    $VersionName = "0.1-Beta"
}

Write-Host "Versao detetada no build.gradle.kts: v$VersionName (Build $VersionCode)" -ForegroundColor Green

# 2. Compilar APK
Write-Host "A compilar APK com chave partilhada (assembleDebug)..." -ForegroundColor Yellow
Set-Location $VeraWattDir
& .\gradlew.bat assembleDebug --no-daemon

$ApkSource = Join-Path $VeraWattDir "app\build\outputs\apk\debug\app-debug.apk"
if (-not (Test-Path $ApkSource)) {
    Write-Error "APK nao foi gerado em $ApkSource"
}

$ApkDestName = "VeraWatt-v$VersionName.apk"
$ApkDestDir = Join-Path $StoppStoreDir "assets\apks"
$ApkDestPath = Join-Path $ApkDestDir $ApkDestName

# 3. Copiar para Stopp Store
Write-Host "A copiar APK para $ApkDestPath..." -ForegroundColor Yellow
if (-not (Test-Path $ApkDestDir)) {
    New-Item -ItemType Directory -Path $ApkDestDir -Force | Out-Null
}
Copy-Item $ApkSource $ApkDestPath -Force

$SizeMb = [math]::Ceiling((Get-Item $ApkDestPath).Length / 1MB)
Write-Host "APK copiado com sucesso! Tamanho: ~${SizeMb} MB" -ForegroundColor Green

# 4. Atualizar store-version.json
$StoreJsonPath = Join-Path $StoppStoreDir "store-version.json"
if (Test-Path $StoreJsonPath) {
    Write-Host "A atualizar store-version.json..." -ForegroundColor Yellow
    $JsonObj = Get-Content $StoreJsonPath -Raw -Encoding UTF8 | ConvertFrom-Json
    
    if (-not $JsonObj.apps) {
        $JsonObj | Add-Member -MemberType NoteProperty -Name "apps" -Value (New-Object PSObject)
    }
    
    $AppInfo = [PSCustomObject]@{
        name = "Vera Watt"
        version_code = $VersionCode
        version_name = $VersionName
        apk_url = "assets/apks/$ApkDestName"
        package_name = "com.vera_watt"
        size_mb = $SizeMb
        changelog = @(
            "Atualizacao automatica Vera Watt v$VersionName (Build $VersionCode).",
            "Sincronizacao de melhorias e estabilidade do ecossistema."
        )
    }
    
    $JsonObj.apps.'com.vera_watt' = $AppInfo
    $NewJson = $JsonObj | ConvertTo-Json -Depth 10
    [System.IO.File]::WriteAllText($StoreJsonPath, $NewJson, [System.Text.Encoding]::UTF8)
    Write-Host "store-version.json atualizado!" -ForegroundColor Green
}

# 5. Atualizar verawatt.html
$HtmlPath = Join-Path $StoppStoreDir "verawatt.html"
if (Test-Path $HtmlPath) {
    Write-Host "A atualizar verawatt.html..." -ForegroundColor Yellow
    $HtmlContent = Get-Content $HtmlPath -Raw -Encoding UTF8
    
    $HtmlContent = [regex]::Replace($HtmlContent, 'data-target-version-code="[0-9]+"', "data-target-version-code=`"$VersionCode`"")
    $HtmlContent = [regex]::Replace($HtmlContent, 'data-target-version-name="[^"]+"', "data-target-version-name=`"$VersionName`"")
    $HtmlContent = [regex]::Replace($HtmlContent, 'data-apk-size="[0-9]+"', "data-apk-size=`"$SizeMb`"")
    $HtmlContent = [regex]::Replace($HtmlContent, 'data-apk-url="assets/apks/VeraWatt-v[0-9a-zA-Z._-]+\.apk"', "data-apk-url=`"assets/apks/$ApkDestName`"")
    $HtmlContent = [regex]::Replace($HtmlContent, "triggerAppDownload\('Vera Watt', 'assets/apks/VeraWatt-v[0-9a-zA-Z._-]+\.apk', [0-9]+\)", "triggerAppDownload('Vera Watt', 'assets/apks/$ApkDestName', $SizeMb)")
    $HtmlContent = [regex]::Replace($HtmlContent, 'VeraWatt-v[0-9a-zA-Z._-]+\.apk', $ApkDestName)
    $HtmlContent = [regex]::Replace($HtmlContent, 'Instalar APK \(v[0-9a-zA-Z._-]+\)', "Instalar APK (v$VersionName)")
    $HtmlContent = [regex]::Replace($HtmlContent, '<strong>v[0-9a-zA-Z._-]+</strong>', "<strong>v$VersionName</strong>")
    $HtmlContent = [regex]::Replace($HtmlContent, '<strong>~[0-9]+ MB</strong>', "<strong>~$SizeMb MB</strong>")
    
    [System.IO.File]::WriteAllText($HtmlPath, $HtmlContent, [System.Text.Encoding]::UTF8)
    Write-Host "verawatt.html atualizado!" -ForegroundColor Green
}

# 6. Atualizar index.html
$IndexHtmlPath = Join-Path $StoppStoreDir "index.html"
if (Test-Path $IndexHtmlPath) {
    Write-Host "A atualizar index.html..." -ForegroundColor Yellow
    $IndexContent = Get-Content $IndexHtmlPath -Raw -Encoding UTF8
    
    $IndexContent = [regex]::Replace($IndexContent, 'id="app-card-com\.vera_watt"([^>]+)data-target-version-code="[0-9]+"', "id=`"app-card-com.vera_watt`"`$1data-target-version-code=`"$VersionCode`"")
    $IndexContent = [regex]::Replace($IndexContent, 'id="app-card-com\.vera_watt"([^>]+)data-target-version-name="[^"]+"', "id=`"app-card-com.vera_watt`"`$1data-target-version-name=`"$VersionName`"")
    $IndexContent = [regex]::Replace($IndexContent, 'id="app-card-com\.vera_watt"([^>]+)data-apk-size="[0-9]+"', "id=`"app-card-com.vera_watt`"`$1data-apk-size=`"$SizeMb`"")
    $IndexContent = [regex]::Replace($IndexContent, 'id="app-card-com\.vera_watt"([^>]+)data-apk-url="assets/apks/VeraWatt-v[0-9a-zA-Z._-]+\.apk"', "id=`"app-card-com.vera_watt`"`$1data-apk-url=`"assets/apks/$ApkDestName`"")
    $IndexContent = [regex]::Replace($IndexContent, "triggerAppDownload\('Vera Watt', 'assets/apks/VeraWatt-v[0-9a-zA-Z._-]+\.apk', [0-9]+\)", "triggerAppDownload('Vera Watt', 'assets/apks/$ApkDestName', $SizeMb)")
    
    [System.IO.File]::WriteAllText($IndexHtmlPath, $IndexContent, [System.Text.Encoding]::UTF8)
    Write-Host "index.html atualizado!" -ForegroundColor Green
}

Write-Host "`nProcesso concluido com sucesso!" -ForegroundColor Cyan
Write-Host "Pronto para git push na Stopp Store quando quiseres publicar."
