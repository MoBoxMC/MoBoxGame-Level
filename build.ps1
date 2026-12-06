param(
    [switch]$SkipTests,
    [string]$LocalRepository = (Join-Path (Split-Path -Parent $PSScriptRoot) ".m2repo")
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$mvn = Join-Path $root "mvnw.cmd"

Write-Host "==== MoBoxGame-Level 构建 ===="

if (-not (Test-Path -LiteralPath $mvn)) {
    Write-Host "找不到 Maven Wrapper：$mvn"
    exit 1
}

$repoArgument = "-Dmaven.repo.local=" + ($LocalRepository -replace "\\", "/")

Push-Location $root
try {
    if ($SkipTests) {
        & $mvn -B clean package $repoArgument -DskipTests
    } else {
        & $mvn -B clean package $repoArgument
    }
    if ($LASTEXITCODE -ne 0) {
        Write-Host "构建失败，退出码：$LASTEXITCODE"
        exit $LASTEXITCODE
    }
    Write-Host "构建完成：target\MoBoxGame-Level.jar"
} finally {
    Pop-Location
}