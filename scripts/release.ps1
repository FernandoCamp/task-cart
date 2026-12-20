param(
    [string]$VersionName,
    [int]$VersionCode = 0,
    [string]$ServerHost = "fernando@192.168.0.56",
    [string]$Repo = "FernandoCamp/task-cart",
    [switch]$DryRun,
    [switch]$SkipGitPush
)

$ErrorActionPreference = "Stop"

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
$gradleFile = Join-Path $repoRoot "app\build.gradle.kts"
$jdkHome = "C:\Users\ferna\.jdks\ms-21.0.7"
$androidHome = "C:\Users\ferna\AppData\Local\Android\Sdk"
$gh = if (Get-Command gh -ErrorAction SilentlyContinue) { (Get-Command gh).Source } else { "C:\Program Files\GitHub CLI\gh.exe" }

if (-not (Test-Path $jdkHome)) { throw "JDK 21 not found at $jdkHome" }
if (-not (Test-Path $gh)) { throw "gh CLI not found at $gh" }

# 1. Read or bump version in app/build.gradle.kts
$gradleContent = Get-Content -Path $gradleFile -Raw
$currentCodeMatch = [regex]::Match($gradleContent, 'versionCode\s*=\s*(\d+)')
$currentNameMatch = [regex]::Match($gradleContent, 'versionName\s*=\s*"([^"]+)"')
if (-not $currentCodeMatch.Success -or -not $currentNameMatch.Success) {
    throw "Could not parse versionCode/versionName from $gradleFile"
}

$targetCode = [int]$currentCodeMatch.Groups[1].Value
$targetName = $currentNameMatch.Groups[1].Value

if ($VersionCode -gt 0 -or -not [string]::IsNullOrWhiteSpace($VersionName)) {
    if ($VersionCode -le 0) { $targetCode = $targetCode + 1 } else { $targetCode = $VersionCode }
    if (-not [string]::IsNullOrWhiteSpace($VersionName)) { $targetName = $VersionName.TrimStart('v') }

    $gradleContent = [regex]::Replace($gradleContent, 'versionCode\s*=\s*\d+', "versionCode = $targetCode", 1)
    $gradleContent = [regex]::Replace($gradleContent, 'versionName\s*=\s*"[^"]+"', "versionName = `"$targetName`"", 1)
    [System.IO.File]::WriteAllText($gradleFile, $gradleContent, (New-Object System.Text.UTF8Encoding($false)))
    Write-Host "Updated app/build.gradle.kts -> versionCode=$targetCode, versionName=$targetName" -ForegroundColor Cyan
}

$tagName = "v$targetName"
Write-Host "Building TaskCart $tagName (versionCode=$targetCode)..." -ForegroundColor Green

$sw = [System.Diagnostics.Stopwatch]::StartNew()
$tmpDir = Join-Path $env:TEMP ("taskcart-release-" + [guid]::NewGuid().ToString("N"))
New-Item -ItemType Directory -Path $tmpDir | Out-Null

try {
    # 2. Fetch signing secrets + keystore from home server into temp dir (never printed)
    $keystorePath = Join-Path $tmpDir "taskcart-release.jks"
    scp -q "${ServerHost}:~/taskcart-signing/taskcart-release.jks" $keystorePath
    if ($LASTEXITCODE -ne 0 -or -not (Test-Path $keystorePath)) {
        throw "Failed to fetch keystore from ${ServerHost}:~/taskcart-signing/taskcart-release.jks"
    }

    $envLines = ssh $ServerHost "cat ~/taskcart-signing/.env"
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to read ~/taskcart-signing/.env from $ServerHost"
    }

    $signingEnv = @{}
    foreach ($line in $envLines) {
        if ($line -match '^([A-Z_]+)=(.*)$') {
            $signingEnv[$Matches[1]] = $Matches[2].Trim()
        }
    }

    foreach ($k in @("KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")) {
        if (-not $signingEnv.ContainsKey($k) -or [string]::IsNullOrWhiteSpace($signingEnv[$k])) {
            throw "Missing $k in remote ~/taskcart-signing/.env"
        }
    }

    # 3. Build signed release APK using warm local Gradle daemon + build cache
    $env:JAVA_HOME = $jdkHome
    $env:ANDROID_HOME = $androidHome
    $env:KEYSTORE_PATH = $keystorePath
    $env:KEYSTORE_PASSWORD = $signingEnv["KEYSTORE_PASSWORD"]
    $env:KEY_ALIAS = $signingEnv["KEY_ALIAS"]
    $env:KEY_PASSWORD = $signingEnv["KEY_PASSWORD"]

    Push-Location $repoRoot
    try {
        & .\gradlew.bat assembleRelease -x lintVitalRelease --build-cache
        if ($LASTEXITCODE -ne 0) {
            throw "Gradle assembleRelease failed (exit $LASTEXITCODE)"
        }
    } finally {
        Pop-Location
    }

    # 4. Prepare assets & version.json
    $apkSource = Join-Path $repoRoot "app\build\outputs\apk\release\app-release.apk"
    if (-not (Test-Path $apkSource)) {
        throw "Signed APK not found at $apkSource"
    }

    $apkOut = Join-Path $tmpDir "app-release.apk"
    Copy-Item -Path $apkSource -Destination $apkOut -Force
    $apkSizeMb = [math]::Round((Get-Item $apkOut).Length / 1MB, 2)
    $sha256 = (Get-FileHash -Path $apkOut -Algorithm SHA256).Hash.ToLower()

    $versionJsonPath = Join-Path $tmpDir "version.json"
    $versionObj = [ordered]@{
        versionCode = $targetCode
        versionName = $targetName
        apkUrl      = "https://github.com/$Repo/releases/latest/download/app-release.apk"
        sha256      = $sha256
    }
    $versionJson = $versionObj | ConvertTo-Json -Depth 3
    [System.IO.File]::WriteAllText($versionJsonPath, $versionJson + "`n", (New-Object System.Text.UTF8Encoding($false)))

    $sw.Stop()
    Write-Host ""
    Write-Host "Build ready in $([math]::Round($sw.Elapsed.TotalSeconds, 1))s!" -ForegroundColor Green
    Write-Host "  APK size : ${apkSizeMb} MB"
    Write-Host "  SHA-256  : $sha256"
    Write-Host "  version  : $tagName (code $targetCode)"

    if ($DryRun) {
        Write-Host "[DryRun] Skipping GitHub Release upload and git push." -ForegroundColor Yellow
        return
    }

    # 5. Commit/tag (push master without triggering duplicate tag CI run)
    if (-not $SkipGitPush) {
        Push-Location $repoRoot
        try {
            git add app/build.gradle.kts
            $hasChanges = git diff --cached --name-only
            if ($hasChanges) {
                git commit -m "chore(release): bump version to $targetName (versionCode $targetCode)"
            }
            git tag -f $tagName
            git push origin master
        } finally {
            Pop-Location
        }
    }

    # 6. Publish GitHub Release directly
    & $gh release create $tagName $apkOut $versionJsonPath `
        -R $Repo `
        --title "TaskCart $tagName" `
        --generate-notes
    if ($LASTEXITCODE -ne 0) {
        throw "gh release create failed (exit $LASTEXITCODE)"
    }

    Write-Host "Published: https://github.com/$Repo/releases/tag/$tagName" -ForegroundColor Green
} finally {
    # Always wipe temporary keystore and signing env vars
    Remove-Item Env:KEYSTORE_PATH -ErrorAction SilentlyContinue
    Remove-Item Env:KEYSTORE_PASSWORD -ErrorAction SilentlyContinue
    Remove-Item Env:KEY_ALIAS -ErrorAction SilentlyContinue
    Remove-Item Env:KEY_PASSWORD -ErrorAction SilentlyContinue
    if (Test-Path $tmpDir) {
        Remove-Item -Recurse -Force $tmpDir
    }
}
