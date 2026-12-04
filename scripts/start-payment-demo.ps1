$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path -Parent $PSScriptRoot
Set-Location -LiteralPath $projectRoot

# Prefer the project JDK when installed; otherwise Maven uses JAVA_HOME/PATH.
foreach ($jdkRelativePath in @('.tools/jdk25/jdk-25.0.5.1+2', '.tools/jdk', '.tools/jdk-25')) {
    $jdkPath = Join-Path $projectRoot $jdkRelativePath
    if (Test-Path -LiteralPath (Join-Path $jdkPath 'bin/java.exe')) {
        $env:JAVA_HOME = $jdkPath
        break
    }
}
$mavenPath = Join-Path $projectRoot '.tools/apache-maven-3.9.11/bin/mvn.cmd'
$mavenArguments = @('spring-boot:run', '-Dspring-boot.run.profiles=local,payment-test', '-Dspring-boot.run.arguments=--spring.thymeleaf.cache=false')
if (Test-Path -LiteralPath $mavenPath) {
    $mavenArguments = @('-Dmaven.repo.local=.tools/m2') + $mavenArguments
} else {
    $mavenPath = Join-Path $projectRoot 'mvnw.cmd'
}
Write-Host 'Imperio Gym: pago simulado en http://localhost:8080 (sin cobros reales).'
& $mavenPath @mavenArguments
exit $LASTEXITCODE
