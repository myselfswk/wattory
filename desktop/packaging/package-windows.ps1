$ErrorActionPreference = "Stop"

Push-Location "$PSScriptRoot\.."
try {
    cargo build --release -p wattory-app
    $distDir = Join-Path $PSScriptRoot "dist\wattory-windows-x64"
    New-Item -ItemType Directory -Force -Path $distDir | Out-Null
    Copy-Item "target\release\wattory-app.exe" (Join-Path $distDir "wattory.exe") -Force
    Copy-Item "..\README.md" (Join-Path $distDir "README.md") -Force
    Copy-Item "..\LICENSE" (Join-Path $distDir "LICENSE") -Force

    $zipPath = Join-Path $PSScriptRoot "dist\wattory-windows-x64-portable.zip"
    if (Test-Path $zipPath) { Remove-Item $zipPath -Force }
    Compress-Archive -Path "$distDir\*" -DestinationPath $zipPath
    Write-Host "Created portable Windows package: $zipPath"
    Write-Host "Note: Authenticode signing requires the owner's code-signing certificate."
} finally {
    Pop-Location
}
