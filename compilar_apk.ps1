# ==============================================================================
# VeraWatt - Sistema Unificado 1-Click: Compilacao + Web XAMPP + Stopp Store
# Sincroniza automaticamente a versao em AppVersion.kt, Portal Web e Stopp Store
# ==============================================================================

[Console]::OutputEncoding = [System.Text.Encoding]::UTF8
$OutputEncoding = [System.Text.Encoding]::UTF8

$projectRoot = $PSScriptRoot
Set-Location $projectRoot

Write-Host "==========================================================" -ForegroundColor Cyan
Write-Host " VeraWatt - Compilador & Sincronizador Automatico (1-Click)" -ForegroundColor Cyan
Write-Host "==========================================================" -ForegroundColor Cyan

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
    exit 1
}

$env:JAVA_HOME = $detectedJava
Write-Host "[OK] Java SDK: $detectedJava" -ForegroundColor Green

# 2. Ler versao do app/build.gradle.kts e sincronizar AppVersion.kt automaticamente
$gradleKtsPath = Join-Path $projectRoot "app\build.gradle.kts"
$versionName = "0.7-Beta"
$versionCode = 7

if (Test-Path $gradleKtsPath) {
    $content = Get-Content -Path $gradleKtsPath -Raw -Encoding UTF8
    if ($content -match 'versionName\s*=\s*"([^"]+)"') {
        $versionName = $matches[1]
    }
    if ($content -match 'versionCode\s*=\s*([0-9]+)') {
        $versionCode = [int]$matches[1]
    }
}

$shortVer = $versionName -replace '-Beta$', ''
$appVersionKtPath = Join-Path $projectRoot "app\src\main\java\com\vera_watt\AppVersion.kt"
$appVersionKtContent = @"
package com.vera_watt

object AppVersion {
    const val CODE = $versionCode
    const val NAME = "$versionName"
}
"@
[System.IO.File]::WriteAllText($appVersionKtPath, $appVersionKtContent, (New-Object System.Text.UTF8Encoding($false)))

Write-Host "[INFO] Versao ativa: v$versionName (Build $versionCode)" -ForegroundColor Cyan
Write-Host "[INFO] A compilar APK Release assinado..." -ForegroundColor Yellow

# 3. Executar Gradle Release
$gradlew = Join-Path $projectRoot "gradlew.bat"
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
$apkSizeMB = [math]::Round($apkItem.Length / 1MB, 1)
$apkSizeInt = [math]::Max(1, [int][math]::Round($apkItem.Length / 1MB))
$finalApkName = "VeraWatt-v$versionName.apk"

Write-Host "`n==========================================================" -ForegroundColor Green
Write-Host " Compilacao Concluida! APK: $finalApkName ($apkSizeMB MB)" -ForegroundColor Green
Write-Host "==========================================================" -ForegroundColor Green

# 5. Copiar para o Ambiente de Trabalho
$desktopApk = "C:\Users\Gustavo\Desktop\$finalApkName"
Copy-Item -Path $builtApk -Destination $desktopApk -Force
Write-Host "[OK] Ambiente de Trabalho -> $desktopApk" -ForegroundColor Green

# 6. Atualizar Portal Web VeraWatt (XAMPP)
$webRoot = (Resolve-Path "C:\xampp\htdocs\*Ano\VeraWatt" -ErrorAction SilentlyContinue | Select-Object -First 1).Path
if ($webRoot -and (Test-Path $webRoot)) {
    $webApkDir = Join-Path $webRoot "assets\App"
    if (-not (Test-Path $webApkDir)) {
        New-Item -ItemType Directory -Path $webApkDir -Force | Out-Null
    }
    $webApkDest = Join-Path $webApkDir $finalApkName
    Copy-Item -Path $builtApk -Destination $webApkDest -Force

    # Atualizar api_version.php automaticamente
    $apiVersionPath = Join-Path $webRoot "api_version.php"
    if (Test-Path $apiVersionPath) {
        $apiPhp = @"
<?php
header('Content-Type: application/json; charset=utf-8');
header('Access-Control-Allow-Origin: *');

// Endpoint atualizado automaticamente pelo compilador VeraWatt
echo json_encode([
    'sucesso' => true,
    'version_code' => $versionCode,
    'version_name' => '$versionName',
    'min_version_code' => 1,
    'title' => 'Nova Versao Disponivel (v$versionName)',
    'message' => 'Versao $versionName disponivel na Stopp Store com novo design Dark Botanical Emerald Glassmorphism, Smart Things Multi-Marca e Suporte.',
    'download_url' => 'https://gustavosanz.github.io/Stopp-Store/verawatt.html',
    'store_url' => 'https://gustavosanz.github.io/Stopp-Store/verawatt.html',
    'apk_url' => 'https://gustavosanz.taila8ef3d.ts.net/2%C2%BA_Ano/VeraWatt/assets/App/$finalApkName'
], JSON_UNESCAPED_UNICODE | JSON_PRETTY_PRINT);
?>
"@
        [System.IO.File]::WriteAllText($apiVersionPath, $apiPhp, (New-Object System.Text.UTF8Encoding($false)))
    }

    # Atualizar referencias de ficheiro APK em app.php, dashboard.php e process_enviar_app.php
    foreach ($phpFile in @("app.php", "dashboard.php", "process_enviar_app.php")) {
        $fullPhp = Join-Path $webRoot $phpFile
        if (Test-Path $fullPhp) {
            $phpText = [System.IO.File]::ReadAllText($fullPhp, [System.Text.Encoding]::UTF8)
            $phpText = [regex]::Replace($phpText, 'VeraWatt-v[0-9a-zA-Z._-]+\.apk', $finalApkName)
            $phpText = [regex]::Replace($phpText, 'VeraWatt App Oficial v[0-9.]+ Beta', "VeraWatt App Oficial v$shortVer Beta")
            $phpText = [regex]::Replace($phpText, 'Build Oficial v[0-9.]+ Beta', "Build Oficial v$shortVer Beta")
            $phpText = [regex]::Replace($phpText, '<h3>VeraWatt App v[0-9.]+</h3>', "<h3>VeraWatt App v$shortVer</h3>")
            [System.IO.File]::WriteAllText($fullPhp, $phpText, (New-Object System.Text.UTF8Encoding($false)))
        }
    }
    Write-Host "[OK] Portal Web XAMPP sincronizado para v$versionName -> $webApkDest" -ForegroundColor Green
}

# 7. Atualizar Stopp Store automaticamente (Desktop\Stopp-Store e E:\Stopp-Store se existir)
$stoppStoreDirs = @(
    "C:\Users\Gustavo\Desktop\Stopp-Store",
    "E:\Stopp-Store",
    "D:\Stopp-Store"
)

foreach ($storeDir in $stoppStoreDirs) {
    if (Test-Path $storeDir) {
        Write-Host "`n[STOPP STORE] A sincronizar repositorio em: $storeDir" -ForegroundColor Cyan

        # 7.1 Copiar APK para assets/apks e limpar versoes antigas da VeraWatt
        $apksDir = Join-Path $storeDir "assets\apks"
        if (-not (Test-Path $apksDir)) {
            New-Item -ItemType Directory -Path $apksDir -Force | Out-Null
        }
        Get-ChildItem -Path $apksDir -Filter "VeraWatt-v*.apk" -ErrorAction SilentlyContinue | Where-Object { $_.Name -ne $finalApkName } | Remove-Item -Force
        $storeApkPath = Join-Path $apksDir $finalApkName
        Copy-Item -Path $builtApk -Destination $storeApkPath -Force
        Write-Host "  -> APK copiado: assets/apks/$finalApkName" -ForegroundColor Green

        # 7.2 Atualizar store-version.json
        $storeJsonPath = Join-Path $storeDir "store-version.json"
        if (Test-Path $storeJsonPath) {
            $jsonObj = Get-Content $storeJsonPath -Raw -Encoding UTF8 | ConvertFrom-Json
            if (-not $jsonObj.apps) {
                $jsonObj | Add-Member -MemberType NoteProperty -Name "apps" -Value (New-Object PSObject)
            }
            $appInfo = [PSCustomObject]@{
                name = "Vera Watt"
                version_code = $versionCode
                version_name = $versionName
                apk_url = "assets/apks/$finalApkName"
                package_name = "com.vera_watt"
                size_mb = $apkSizeInt
                changelog = @(
                    "Redesign integral Dark Botanical Emerald & Glassmorphism alinhado com o novo portal VeraWatt.",
                    "Popup nativo de Registo, Login e Recuperacao de Palavra-passe com envio automatico de e-mails.",
                    "Integracao do ecossistema Smart Things Multi-Marca e Centro de Suporte com Tickets (VW-SUP).",
                    "Compilacao automatica v$versionName (Build $versionCode)."
                )
            }
            $jsonObj.apps.'com.vera_watt' = $appInfo
            $newJson = $jsonObj | ConvertTo-Json -Depth 10
            [System.IO.File]::WriteAllText($storeJsonPath, $newJson, (New-Object System.Text.UTF8Encoding($false)))
            Write-Host "  -> store-version.json atualizado (v$versionName, Build $versionCode)" -ForegroundColor Green
        }

        # 7.3 Atualizar verawatt.html
        $vwHtmlPath = Join-Path $storeDir "verawatt.html"
        if (Test-Path $vwHtmlPath) {
            $html = [System.IO.File]::ReadAllText($vwHtmlPath, [System.Text.Encoding]::UTF8)
            $html = [regex]::Replace($html, 'data-target-version-code="[0-9]+"', "data-target-version-code=`"$versionCode`"")
            $html = [regex]::Replace($html, 'data-target-version-name="[^"]+"', "data-target-version-name=`"$versionName`"")
            $html = [regex]::Replace($html, 'data-apk-size="[0-9]+"', "data-apk-size=`"$apkSizeInt`"")
            $html = [regex]::Replace($html, 'data-apk-url="assets/apks/VeraWatt-v[0-9a-zA-Z._-]+\.apk"', "data-apk-url=`"assets/apks/$finalApkName`"")
            $html = [regex]::Replace($html, "triggerAppDownload\('Vera Watt',\s*'assets/apks/VeraWatt-v[0-9a-zA-Z._-]+\.apk',\s*[0-9]+\)", "triggerAppDownload('Vera Watt', 'assets/apks/$finalApkName', $apkSizeInt)")
            $html = [regex]::Replace($html, 'VeraWatt-v[0-9a-zA-Z._-]+\.apk', $finalApkName)
            $html = [regex]::Replace($html, 'Instalar APK \(v[0-9a-zA-Z._-]+\)', "Instalar APK (v$versionName)")
            $html = [regex]::Replace($html, '(<span>Vers[^<]*o</span>\s*<strong>)v?[0-9a-zA-Z._-]+(</strong>)', ('${1}v' + $versionName + '${2}'))
            $html = [regex]::Replace($html, '(<span>Tamanho</span>\s*<strong>)~?[0-9.]+\s*MB(</strong>)', ('${1}~' + $apkSizeMB + ' MB${2}'))
            $html = [regex]::Replace($html, 'Novidades da Vers[^<]*o [0-9a-zA-Z._-]+', ("Novidades da Vers" + [char]0x00E3 + "o $versionName"))
            $html = [regex]::Replace($html, 'assets/js/app\.js\?v=[0-9]+', "assets/js/app.js?v=$((10 + $versionCode))")
            $html = [regex]::Replace($html, 'assets/js/download\.js\?v=[0-9]+', "assets/js/download.js?v=$((10 + $versionCode))")
            [System.IO.File]::WriteAllText($vwHtmlPath, $html, (New-Object System.Text.UTF8Encoding($false)))
            Write-Host "  -> verawatt.html atualizado" -ForegroundColor Green
        }

        # 7.4 Atualizar index.html (Bloco do card com.vera_watt e simulador)
        $idxHtmlPath = Join-Path $storeDir "index.html"
        if (Test-Path $idxHtmlPath) {
            $idx = [System.IO.File]::ReadAllText($idxHtmlPath, [System.Text.Encoding]::UTF8)
            $idx = [regex]::Replace($idx, 'id="app-card-com\.vera_watt"([^>]+)data-target-version-code="[0-9]+"', ('id="app-card-com.vera_watt"${1}data-target-version-code="' + $versionCode + '"'))
            $idx = [regex]::Replace($idx, 'id="app-card-com\.vera_watt"([^>]+)data-target-version-name="[^"]+"', ('id="app-card-com.vera_watt"${1}data-target-version-name="' + $versionName + '"'))
            $idx = [regex]::Replace($idx, 'id="app-card-com\.vera_watt"([^>]+)data-apk-size="[0-9]+"', ('id="app-card-com.vera_watt"${1}data-apk-size="' + $apkSizeInt + '"'))
            $idx = [regex]::Replace($idx, 'id="app-card-com\.vera_watt"([^>]+)data-apk-url="assets/apks/VeraWatt-v[0-9a-zA-Z._-]+\.apk"', ('id="app-card-com.vera_watt"${1}data-apk-url="assets/apks/' + $finalApkName + '"'))
            $idx = [regex]::Replace($idx, '(<article[^>]+id="app-card-com\.vera_watt"[\s\S]*?<span class="badge-version badge-green">)v[0-9a-zA-Z._-]+(</span>)', ('${1}v' + $versionName + '${2}'))
            $idx = [regex]::Replace($idx, '(id="app-card-com\.vera_watt"[\s\S]*?<span>Tamanho</span>\s*<strong>)~?[0-9.]+\s*MB(</strong>)', ('${1}~' + $apkSizeInt + ' MB${2}'))
            $idx = [regex]::Replace($idx, "triggerAppDownload\('Vera Watt',\s*'assets/apks/VeraWatt-v[0-9a-zA-Z._-]+\.apk',\s*[0-9]+\)", "triggerAppDownload('Vera Watt', 'assets/apks/$finalApkName', $apkSizeInt)")
            $idx = [regex]::Replace($idx, "simSetVeraWattInstalled\(true,\s*[0-9]+,\s*'[^']+'\)", "simSetVeraWattInstalled(true, $versionCode, '$versionName')")
            $idx = [regex]::Replace($idx, 'assets/js/app\.js\?v=[0-9]+', "assets/js/app.js?v=$((10 + $versionCode))")
            $idx = [regex]::Replace($idx, 'assets/js/download\.js\?v=[0-9]+', "assets/js/download.js?v=$((10 + $versionCode))")
            [System.IO.File]::WriteAllText($idxHtmlPath, $idx, (New-Object System.Text.UTF8Encoding($false)))
            Write-Host "  -> index.html atualizado" -ForegroundColor Green
        }

        # 7.5 Atualizar assets/js/app.js, assets/js/download.js e sw.js (Registry, simulador e cache bust)
        $swVersion = 6 + $versionCode
        $swPath = Join-Path $storeDir "sw.js"
        if (Test-Path $swPath) {
            $swText = [System.IO.File]::ReadAllText($swPath, [System.Text.Encoding]::UTF8)
            $swText = [regex]::Replace($swText, "const CACHE_NAME = 'stopp-store-v[0-9]+';", "const CACHE_NAME = 'stopp-store-v$swVersion';")
            [System.IO.File]::WriteAllText($swPath, $swText, (New-Object System.Text.UTF8Encoding($false)))
        }

        $appJsPath = Join-Path $storeDir "assets\js\app.js"
        if (Test-Path $appJsPath) {
            $appJs = [System.IO.File]::ReadAllText($appJsPath, [System.Text.Encoding]::UTF8)
            $appJs = [regex]::Replace(
                $appJs,
                "(pkg:\s*'com\.vera_watt'[\s\S]*?targetCode:\s*)[0-9]+(,\s*targetName:\s*')[^']+(',\s*apkUrl:\s*')assets/apks/VeraWatt-v[0-9a-zA-Z._-]+\.apk(',\s*size:\s*)[0-9]+",
                ('${1}' + $versionCode + '${2}' + $versionName + '${3}assets/apks/' + $finalApkName + '${4}' + $apkSizeInt)
            )
            $appJs = [regex]::Replace($appJs, 'VeraWatt-v[0-9a-zA-Z._-]+\.apk', $finalApkName)
            $appJs = [regex]::Replace($appJs, "function simSetVeraWattInstalled\(isInstalled,\s*code\s*=\s*[0-9]+,\s*name\s*=\s*'[^']+'\)", "function simSetVeraWattInstalled(isInstalled, code = $versionCode, name = '$versionName')")
            $appJs = [regex]::Replace($appJs, "Instalada e Atualizada \(v[0-9a-zA-Z._-]+ / Code [0-9]+\)", "Instalada e Atualizada (v$versionName / Code $versionCode)")
            $appJs = [regex]::Replace($appJs, "sw\.js\?v=[0-9]+", "sw.js?v=$swVersion")
            $appJs = [regex]::Replace($appJs, "stopp-store-v[0-9]+", "stopp-store-v$swVersion")
            [System.IO.File]::WriteAllText($appJsPath, $appJs, (New-Object System.Text.UTF8Encoding($false)))
            Write-Host "  -> assets/js/app.js sincronizado para v$versionName (Build $versionCode)" -ForegroundColor Green
        }

        $dlJsPath = Join-Path $storeDir "assets\js\download.js"
        if (Test-Path $dlJsPath) {
            $dlJs = [System.IO.File]::ReadAllText($dlJsPath, [System.Text.Encoding]::UTF8)
            $dlJs = [regex]::Replace($dlJs, "localStorage\.setItem\('sim_version_code_com\.vera_watt',\s*'[0-9]+'\)", "localStorage.setItem('sim_version_code_com.vera_watt', '$versionCode')")
            $dlJs = [regex]::Replace($dlJs, "localStorage\.setItem\('sim_version_name_com\.vera_watt',\s*'[^']+'\)", "localStorage.setItem('sim_version_name_com.vera_watt', '$versionName')")
            [System.IO.File]::WriteAllText($dlJsPath, $dlJs, (New-Object System.Text.UTF8Encoding($false)))
            Write-Host "  -> assets/js/download.js sincronizado para v$versionName" -ForegroundColor Green
        }

        # 7.6 Registar commit automatico e publicar (git push) na Stopp Store (GitHub Pages)
        if (Test-Path (Join-Path $storeDir ".git")) {
            Push-Location $storeDir
            git add assets/apks/ store-version.json verawatt.html index.html assets/js/ sw.js
            $hasStaged = git status --porcelain
            if ($hasStaged) {
                git commit -m "chore(release): atualizar Vera Watt automaticamente para v$versionName (Build $versionCode)" | Out-Null
                Write-Host "  -> Commit local criado na Stopp Store para v$versionName!" -ForegroundColor Green
            }
            Write-Host "  -> A enviar atualizacao para o GitHub Pages da Stopp Store (git push)..." -ForegroundColor Yellow
            git push origin main
            if ($LASTEXITCODE -eq 0) {
                Write-Host "  -> Stopp Store publicada online com sucesso (v$versionName)!" -ForegroundColor Green
            } else {
                Write-Host "  -> [AVISO] Nao foi possivel fazer git push em $storeDir." -ForegroundColor Yellow
            }
            Pop-Location
        }
    }
}

Write-Host "`n[CONCLUIDO] O APK v$versionName (Build $versionCode) foi compilado e sincronizado no Desktop, XAMPP e Stopp Store!" -ForegroundColor Cyan
