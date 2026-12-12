param(
    [string]$NdkHome = $env:ANDROID_NDK_HOME
)

$ErrorActionPreference = "Stop"

if (-not $NdkHome) {
    $sdkRoot = "$env:LOCALAPPDATA\Android\Sdk\ndk"
    if (Test-Path $sdkRoot) {
        $latest = Get-ChildItem $sdkRoot -Directory | Sort-Object Name -Descending | Select-Object -First 1
        if ($latest) {
            $NdkHome = $latest.FullName
        }
    }
}

if (-not $NdkHome -or -not (Test-Path $NdkHome)) {
    throw "ANDROID_NDK_HOME not found. Install NDK via 'android sdk install ndk/27.2.12479018' or pass -NdkHome."
}

$env:ANDROID_NDK_HOME = $NdkHome
$env:Path = "$env:USERPROFILE\.cargo\bin;" + $env:Path

Write-Host "Using ANDROID_NDK_HOME=$NdkHome"

Push-Location "$PSScriptRoot\rust\pdf_engine"
try {
    cargo ndk -t arm64-v8a -t armeabi-v7a -t x86_64 -o "$PSScriptRoot\app\src\main\jniLibs" build --release
    if ($LASTEXITCODE -ne 0) {
        throw "cargo ndk build failed with exit code $LASTEXITCODE"
    }
}
finally {
    Pop-Location
}

Write-Host "Rust JNI libraries built successfully:"
Get-ChildItem "$PSScriptRoot\app\src\main\jniLibs" -Recurse -Filter "*.so" | ForEach-Object {
    Write-Host ("  {0} ({1:N0} KB)" -f $_.FullName, ($_.Length / 1KB))
}
