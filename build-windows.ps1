$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
if (-not (Get-Command java -ErrorAction SilentlyContinue)) { throw 'Java 8 JDK FX is required. Install it first.' }
if (-not $env:JAVA_HOME) { throw "Set JAVA_HOME to the Java 8 JDK FX installation directory." }
if (-not (Test-Path (Join-Path $env:JAVA_HOME "jre\lib\ext\jfxrt.jar"))) { throw "JAVA_HOME must point to JDK 8 with JavaFX included." }
& {
    $version = '8.14.3'
    $cache = Join-Path $env:LOCALAPPDATA 'SignatureScannerBuild'
    $exe = Join-Path $cache "gradle-$version\bin\gradle.bat"
    if (-not (Test-Path $exe)) {
        New-Item -ItemType Directory -Force $cache | Out-Null
        $archive = Join-Path $cache "gradle-$version-bin.zip"
        $url = "https://services.gradle.org/distributions/gradle-$version-bin.zip"
        Invoke-WebRequest -UseBasicParsing $url -OutFile $archive
        $expected = (Invoke-RestMethod "$url.sha256").Trim()
        $actual = (Get-FileHash $archive -Algorithm SHA256).Hash
        if ($actual -ne $expected) { throw 'Gradle checksum mismatch' }
        Expand-Archive -Path $archive -DestinationPath $cache -Force
    }
    & $exe clean build
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed. See the output above." }
}

Write-Host 'Build complete. Run: java -jar build/app/SignatureScanner.jar'
