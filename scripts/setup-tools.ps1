$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
New-Item -ItemType Directory -Force .tools | Out-Null

if (!(Test-Path '.tools/jdk-25/bin/java.exe')) {
    Invoke-WebRequest `
        'https://api.adoptium.net/v3/binary/latest/25/ga/windows/x64/jdk/hotspot/normal/eclipse' `
        -OutFile '.tools/jdk-25.zip'
    Expand-Archive -LiteralPath '.tools/jdk-25.zip' -DestinationPath '.tools/java25' -Force
    $jdkDir = Get-ChildItem '.tools/java25' -Directory | Select-Object -First 1
    Move-Item -LiteralPath $jdkDir.FullName -Destination '.tools/jdk-25'
    Remove-Item -LiteralPath '.tools/jdk-25.zip' -Force
}

if (!(Test-Path '.tools/apache-maven-3.9.11')) {
    Invoke-WebRequest `
        'https://repo.maven.apache.org/maven2/org/apache/maven/apache-maven/3.9.11/apache-maven-3.9.11-bin.zip' `
        -OutFile '.tools/maven.zip'
    Expand-Archive -LiteralPath '.tools/maven.zip' -DestinationPath '.tools' -Force
}

& '.tools/jdk-25/bin/java.exe' -version
