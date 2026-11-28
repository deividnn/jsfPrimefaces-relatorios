<#
.SYNOPSIS
    Script idempotente de setup e verificacao de ambiente para Windows (JDK 25 e Kiri).
.PARAMETER SkipInstall
    Quando informado, apenas valida o ambiente sem executar instalacoes.
#>
[CmdletBinding()]
param(
    [switch]$SkipInstall
)

# Interrompe a execucao em erros de cmdlets PowerShell
$ErrorActionPreference = "Stop"

# Executa comandos nativos isolando stderr (necessario no PowerShell 5.1 para java -version, docker, etc.)
function Invoke-NativeCapture {
    param([scriptblock]$Command)
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $output = & $Command 2>&1
        $exitCode = $LASTEXITCODE
        return [pscustomobject]@{
            Output   = ($output | Out-String).Trim()
            ExitCode = $exitCode
        }
    } finally {
        $ErrorActionPreference = $prev
    }
}

# Procura instalacoes locais do JDK 25 nos caminhos padrao do Windows
function Find-Jdk25Home {
    $candidates = @(
        "C:\Program Files\Eclipse Adoptium\jdk-25*",
        "C:\Program Files\Java\jdk-25*",
        "$env:LOCALAPPDATA\Programs\Eclipse Adoptium\jdk-25*"
    )
    foreach ($pattern in $candidates) {
        $found = Get-ChildItem -Path $pattern -Directory -ErrorAction SilentlyContinue |
            Sort-Object Name -Descending |
            Select-Object -First 1
        if ($found -and (Test-Path (Join-Path $found.FullName "bin\java.exe"))) {
            return $found.FullName
        }
    }
    return $null
}

# 1. Verificacao e instalacao opcional do Eclipse Temurin JDK 25
Write-Host "=== Verificando JDK 25 ===" -ForegroundColor Cyan
$jdk25Home = Find-Jdk25Home

if (-not $jdk25Home) {
    $javaCmd = Get-Command java -ErrorAction SilentlyContinue
    if ($javaCmd) {
        $ver = Invoke-NativeCapture { java -version }
        if ($ver.Output -match 'version "25(\.|")') {
            $jdk25Home = Split-Path (Split-Path $javaCmd.Source -Parent) -Parent
        }
    }
}

if (-not $jdk25Home -and -not $SkipInstall) {
    Write-Host "Instalando Eclipse Temurin JDK 25 via winget..." -ForegroundColor Yellow
    $install = Invoke-NativeCapture {
        winget install --id EclipseAdoptium.Temurin.25.JDK --exact --silent --accept-package-agreements --accept-source-agreements
    }
    if ($install.ExitCode -ne 0) {
        Write-Warning "Falha ao instalar JDK 25 via winget (codigo $($install.ExitCode)): $($install.Output)"
    }
    $jdk25Home = Find-Jdk25Home
}

# Configura JAVA_HOME e PATH do usuario e da sessao atual caso JDK 25 seja encontrado
if ($jdk25Home) {
    [Environment]::SetEnvironmentVariable("JAVA_HOME", $jdk25Home, "User")
    $env:JAVA_HOME = $jdk25Home
    $jdkBin = Join-Path $jdk25Home "bin"
    if ($env:PATH -notlike "*$jdkBin*") {
        $env:PATH = "$jdkBin;$env:PATH"
    }
    $userPath = [Environment]::GetEnvironmentVariable("Path", "User")
    if ($userPath -notlike "*$jdkBin*") {
        [Environment]::SetEnvironmentVariable("Path", "$jdkBin;$userPath", "User")
    }
    $javaVer = Invoke-NativeCapture { & (Join-Path $jdkBin "java.exe") -version }
    Write-Host "JDK 25 configurado em: $jdk25Home" -ForegroundColor Green
    Write-Host $javaVer.Output
} else {
    Write-Warning "JDK 25 nao encontrado. Execute sem -SkipInstall ou instale EclipseAdoptium.Temurin.25.JDK."
}

# 2. Verificacao e instalacao opcional do Kiri (runkiri.com) via manifesto oficial
Write-Host ""
Write-Host "=== Verificando Kiri (runkiri.com) ===" -ForegroundColor Cyan
$kiriBin = Join-Path $env:LOCALAPPDATA "Kiri\bin"
if ((Test-Path $kiriBin) -and ($env:PATH -notlike "*$kiriBin*")) {
    $env:PATH = "$kiriBin;$env:PATH"
}

$dockerCmd = Get-Command docker -ErrorAction SilentlyContinue
$kiriInstalled = $false
if ($dockerCmd) {
    $ctx = Invoke-NativeCapture { docker context ls }
    if ($ctx.ExitCode -eq 0 -and $ctx.Output -match "kiri") {
        $kiriInstalled = $true
    }
}

if (-not $kiriInstalled -and -not $SkipInstall) {
    Write-Host "Consultando manifesto oficial do Kiri em https://runkiri.com/downloads.js ..." -ForegroundColor Yellow
    $archKey = if ([Environment]::Is64BitOperatingSystem -and $env:PROCESSOR_ARCHITECTURE -eq "ARM64") {
        "windows-arm64"
    } else {
        "windows-x86_64"
    }

    $manifest = (Invoke-WebRequest -Uri "https://runkiri.com/downloads.js" -UseBasicParsing).Content
    $urlPattern = "(?s)$archKey[^""']*(https://[^""'\s]+\.msi)"
    if ($manifest -match $urlPattern) {
        $msiUrl = $Matches[1]
        $msiPath = Join-Path $env:TEMP "kiri-installer.msi"
        Write-Host "Baixando $msiUrl ..." -ForegroundColor Yellow
        Invoke-WebRequest -Uri $msiUrl -OutFile $msiPath -UseBasicParsing
        Write-Host "Instalando Kiri via msiexec..." -ForegroundColor Yellow
        $proc = Start-Process msiexec.exe -ArgumentList "/i `"$msiPath`" /passive /norestart" -Wait -PassThru
        if ($proc.ExitCode -ne 0) {
            throw "Instalacao do Kiri falhou com codigo $($proc.ExitCode)."
        }
        if ((Test-Path $kiriBin) -and ($env:PATH -notlike "*$kiriBin*")) {
            $env:PATH = "$kiriBin;$env:PATH"
        }
        $kiriInstalled = $true
    } else {
        Write-Warning "Nao foi possivel localizar a URL do instalador ($archKey) em downloads.js."
    }
}

if ($kiriInstalled) {
    $dockerVer = Invoke-NativeCapture { docker --version }
    Write-Host "Kiri / Docker CLI disponivel: $($dockerVer.Output)" -ForegroundColor Green
} else {
    Write-Warning "Kiri nao detectado. Visite https://runkiri.com/ ou execute este script sem -SkipInstall."
}

Write-Host ""
Write-Host "=== Verificacao concluida ===" -ForegroundColor Cyan
