param(
    [string]$TomcatHome = 'C:\Program Files\Apache Software Foundation\Tomcat 10.1',
    [ValidateRange(1, 65535)][int]$Port = 8080,
    [switch]$SkipBuild,
    [switch]$Restart
)

$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$bootstrap = Join-Path $TomcatHome 'bin\bootstrap.jar'
if (-not (Test-Path -LiteralPath $bootstrap)) {
    throw "Tomcat 10.1 was not found at $TomcatHome. Supply -TomcatHome."
}
if ($env:JAVA_HOME) {
    $env:JAVA_HOME = $env:JAVA_HOME.Trim().Trim('"')
}
if (-not $env:JAVA_HOME -or -not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
    $env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent (Get-Command javac.exe).Source)
}

Push-Location $project
try {
    if (-not $SkipBuild) {
        $maven = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
        if (-not $maven) {
            $maven = 'C:\Program Files\NetBeans-17\netbeans\java\maven\bin\mvn.cmd'
        }
        if (-not (Test-Path -LiteralPath $maven)) {
            throw 'Add Maven to PATH before running this script.'
        }
        & $maven package
        if ($LASTEXITCODE -ne 0) { throw 'Maven package failed.' }
    }

    $war = 'target\eldercare.war'
    if (-not (Test-Path -LiteralPath $war)) { throw 'Build target\eldercare.war first.' }

    $env:CATALINA_HOME = $TomcatHome
    $env:CATALINA_BASE = Join-Path $project "target\tomcat-$Port"
    if ($Restart) {
        $listeners = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue |
            Select-Object -ExpandProperty OwningProcess -Unique
        foreach ($listener in $listeners) {
            $process = Get-CimInstance Win32_Process -Filter "ProcessId=$listener"
            if ($process.Name -ne 'java.exe' -or $process.CommandLine -notlike "*$env:CATALINA_BASE*org.apache.catalina.startup.Bootstrap*") {
                throw "Port $Port is not owned by this ElderCare project."
            }
            Stop-Process -Id $listener
        }
    }
    foreach ($directory in 'conf', 'logs', 'temp', 'webapps', 'work') {
        New-Item -ItemType Directory -Force -Path (Join-Path $env:CATALINA_BASE $directory) | Out-Null
    }
    foreach ($config in 'catalina.properties', 'context.xml', 'logging.properties', 'web.xml') {
        Copy-Item -LiteralPath (Join-Path $TomcatHome "conf\$config") -Destination (Join-Path $env:CATALINA_BASE 'conf') -Force
    }
    @"
<Server port="-1">
    <Listener className="org.apache.catalina.startup.VersionLoggerListener" />
    <Listener className="org.apache.catalina.core.JreMemoryLeakPreventionListener" />
    <Service name="Catalina">
        <Connector address="127.0.0.1" port="$Port" protocol="HTTP/1.1" />
        <Engine name="Catalina" defaultHost="localhost">
            <Host name="localhost" appBase="webapps" unpackWARs="false" autoDeploy="false" />
        </Engine>
    </Service>
</Server>
"@ | Set-Content -Encoding utf8 -LiteralPath (Join-Path $env:CATALINA_BASE 'conf\server.xml')
    Copy-Item -LiteralPath $war -Destination (Join-Path $env:CATALINA_BASE 'webapps') -Force

    if (-not $env:ELDERCARE_DB_USER) {
        $authDir = Join-Path $project 'target\jdbc-auth'
        $nativeVersion = '12.10.2.x64'
        $dll = "mssql-jdbc_auth-$nativeVersion.dll"
        $dllPath = Join-Path $authDir $dll
        if (-not (Test-Path -LiteralPath $dllPath)) {
            New-Item -ItemType Directory -Force -Path $authDir | Out-Null
            $artifact = "https://repo.maven.apache.org/maven2/com/microsoft/sqlserver/mssql-jdbc_auth/$nativeVersion/$dll"
            Invoke-WebRequest -UseBasicParsing -Uri $artifact -OutFile "$dllPath.download"
            $sha256 = [Security.Cryptography.SHA256]::Create()
            try {
                $digest = [BitConverter]::ToString($sha256.ComputeHash([IO.File]::ReadAllBytes("$dllPath.download"))).Replace('-', '')
            } finally {
                $sha256.Dispose()
            }
            if ($digest -ne '8B3EB5197BA1341A2FF5029F8707FA562B0515BC806B939B8A02608861977A1D') {
                throw 'The JDBC authentication library checksum did not match.'
            }
            Move-Item -LiteralPath "$dllPath.download" -Destination $dllPath -Force
        }
        $env:PATH = "$authDir;$env:PATH"
    }
    if (-not (Test-Path Env:ELDERCARE_DB_TRUST_CERT)) {
        $env:ELDERCARE_DB_TRUST_CERT = 'true'
    }
    if (-not $env:ELDERCARE_ADMISSION_FILES) {
        $env:ELDERCARE_ADMISSION_FILES = Join-Path $project 'data\admission'
    }
    $gmailConfig = Join-Path $project 'data\local-smtp.xml'
    if (-not $env:ELDERCARE_SMTP_HOST -and -not $env:ELDERCARE_RESET_OUTBOX -and (Test-Path -LiteralPath $gmailConfig)) {
        $gmail = Import-Clixml -LiteralPath $gmailConfig
        $env:ELDERCARE_SMTP_HOST = 'smtp.gmail.com'
        $env:ELDERCARE_SMTP_PORT = '587'
        $env:ELDERCARE_SMTP_USER = $gmail.UserName
        $env:ELDERCARE_SMTP_FROM = $gmail.UserName
        $env:ELDERCARE_SMTP_PASSWORD = $gmail.GetNetworkCredential().Password -replace '[\s\p{Cf}]', ''
    }
    if (-not $env:ELDERCARE_SMTP_HOST -and -not $env:ELDERCARE_RESET_OUTBOX) {
        $env:ELDERCARE_RESET_OUTBOX = Join-Path $project "target\reset-outbox-$Port"
    }

    $java = Join-Path $env:JAVA_HOME 'bin\java.exe'
    $juli = Join-Path $TomcatHome 'bin\tomcat-juli.jar'
    $javaArgs = @(
        "-Dcatalina.home=$TomcatHome"
        "-Dcatalina.base=$env:CATALINA_BASE"
        "-Djava.io.tmpdir=$env:CATALINA_BASE\temp"
        "-Djava.util.logging.config.file=$env:CATALINA_BASE\conf\logging.properties"
        '-Djava.util.logging.manager=org.apache.juli.ClassLoaderLogManager'
        '-cp'
        "$bootstrap;$juli"
        'org.apache.catalina.startup.Bootstrap'
        'start'
    )
    Write-Host "ElderCare: http://localhost:$Port/eldercare/"
    & $java @javaArgs
    if ($LASTEXITCODE -ne 0) { throw 'Tomcat exited with an error.' }
} finally {
    Pop-Location
}
