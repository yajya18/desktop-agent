$ErrorActionPreference = "Stop"

# Clear old output
if (Test-Path "build-input") { Remove-Item -Recurse -Force "build-input" }
if (Test-Path "dist") { Remove-Item -Recurse -Force "dist" }
New-Item -ItemType Directory -Force "build-input" | Out-Null
New-Item -ItemType Directory -Force "dist" | Out-Null

Write-Host "Building Maven project..."
if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME\bin\jpackage.exe")) {
    if (Test-Path "C:\Users\arora\AppData\Local\Programs\Eclipse Adoptium\jdk-21.0.13.9-hotspot") {
        $env:JAVA_HOME = "C:\Users\arora\AppData\Local\Programs\Eclipse Adoptium\jdk-21.0.13.9-hotspot"
    } elseif (Test-Path "C:\Program Files\BellSoft\LibericaJDK-21") {
        $env:JAVA_HOME = "C:\Program Files\BellSoft\LibericaJDK-21"
    }
}
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

$mvnCmd = "mvn"
if (-not (Get-Command "mvn" -ErrorAction SilentlyContinue)) {
    if (Test-Path "C:\Program Files\apache-maven-3.9.16\bin\mvn.cmd") {
        $mvnCmd = "C:\Program Files\apache-maven-3.9.16\bin\mvn.cmd"
    } elseif (Test-Path "C:\Program Files\JetBrains\IntelliJ IDEA 2026.2.3\plugins\maven-plugin\lib\maven3\bin\mvn.cmd") {
        $mvnCmd = "C:\Program Files\JetBrains\IntelliJ IDEA 2026.2.3\plugins\maven-plugin\lib\maven3\bin\mvn.cmd"
    }
}
& $mvnCmd -q clean package

Write-Host "Copying jar..."
Copy-Item "target\desktop-agent.jar" "build-input\"
Copy-Item "target\jnativehook-2.2.2.jar" "build-input\"

Write-Host "Running jdeps..."
# Getting required modules using jdeps
$jdepsOutput = jdeps --print-module-deps --ignore-missing-deps --multi-release 21 "build-input\desktop-agent.jar"
$modules = "$jdepsOutput,jdk.crypto.ec,jdk.crypto.cryptoki,java.naming,java.net.http,java.desktop,java.logging,jdk.unsupported"

Write-Host "Running jpackage..."
$iconArg = ""
if (Test-Path "assets\icon.ico") {
    $iconArg = "--icon `"assets\icon.ico`""
}

Invoke-Expression "jpackage --type app-image --name DesktopAgent --input build-input --main-jar desktop-agent.jar --main-class com.agent.core.Main --add-modules $modules --dest dist $iconArg"

Write-Host "Verifying runtime modules..."
$javaExe = "dist\DesktopAgent\runtime\bin\java.exe"
if (Test-Path $javaExe) {
    $listModules = & $javaExe --list-modules
} else {
    $listModules = Get-Content "dist\DesktopAgent\runtime\release" | Select-String "MODULES"
}

$text = ($listModules | Out-String)
if ($text -notmatch "jdk\.crypto\.ec") {
    Write-Error "FATAL: jdk.crypto.ec module is missing from the packaged runtime! TLS connections will fail."
}
if ($text -notmatch "java\.net\.http") {
    Write-Error "FATAL: java.net.http module is missing from the packaged runtime!"
}

Write-Host "Copying licenses and third-party notices..."
Copy-Item "licenses" "dist\DesktopAgent\" -Recurse
if (Test-Path "THIRD_PARTY_NOTICES.md") {
    Copy-Item "THIRD_PARTY_NOTICES.md" "dist\DesktopAgent\"
}

Write-Host "Done. App image created in dist\DesktopAgent\"
Write-Host "WiX Toolset is not installed. To build an MSI/EXE installer, install WiX v3 from https://wixtoolset.org/releases/ and add it to PATH."
