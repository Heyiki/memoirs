param(
    [string[]]$Tasks = @(":app:assembleDebug", ":app:testDebugUnitTest", ":app:lintDebug")
)

$ErrorActionPreference = "Stop"
$projectRoot = $PSScriptRoot
$env:GRADLE_USER_HOME = Join-Path $projectRoot ".tools/gradle-home"
$env:ANDROID_USER_HOME = Join-Path $projectRoot ".android"
$localGradle = Join-Path $projectRoot ".tools/gradle-8.11.1/bin/gradle.bat"
Push-Location $projectRoot
try {
    if (Test-Path -LiteralPath $localGradle) {
        & $localGradle @Tasks --no-daemon
    } else {
        & (Join-Path $projectRoot "gradlew.bat") @Tasks --no-daemon
    }
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
} finally {
    Pop-Location
}
