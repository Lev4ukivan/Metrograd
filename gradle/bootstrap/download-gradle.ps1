param(
    [Parameter(Mandatory = $true)]
    [string]$InstallRoot,
    [string]$Version = '8.14.8'
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$expectedHash = '94da89692fc3ca6d2d0ce6bb48548762ea0f1897ba444286f5c7f3759c7af651'
$downloadUrl = "https://services.gradle.org/distributions/gradle-$Version-bin.zip"
$archivePath = Join-Path $env:TEMP "metrograd-gradle-$Version-bin.zip"
$distributionPath = Join-Path $InstallRoot "gradle-$Version"
$bootstrapError = $null

if (Test-Path (Join-Path $distributionPath 'bin/gradle.bat')) {
    exit 0
}

New-Item -ItemType Directory -Force -Path $InstallRoot | Out-Null
Write-Host "Downloading Gradle $Version. An internet connection is required on the first run."

try {
    Invoke-WebRequest -Uri $downloadUrl -OutFile $archivePath -UseBasicParsing
    $actualHash = (Get-FileHash -Path $archivePath -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($actualHash -ne $expectedHash) {
        throw "Gradle SHA-256 checksum mismatch. The archive will not be extracted. Actual: $actualHash"
    }

    Write-Host 'SHA-256 checksum verified. Extracting Gradle...'
    Expand-Archive -LiteralPath $archivePath -DestinationPath $InstallRoot -Force
}
catch {
    $bootstrapError = $_.Exception.Message
}
finally {
    if (Test-Path $archivePath) {
        Remove-Item -LiteralPath $archivePath -Force -ErrorAction SilentlyContinue
    }
}

if ($bootstrapError) {
    Write-Host "Gradle bootstrap failed: $bootstrapError" -ForegroundColor Red
    exit 1
}

if (-not (Test-Path (Join-Path $distributionPath 'bin/gradle.bat'))) {
    Write-Host "Gradle executable was not found after extraction: $distributionPath" -ForegroundColor Red
    exit 1
}

Write-Host "Gradle $Version is ready."
exit 0
