param(
    [string]$TomcatHome = 'C:\Program Files\Apache Software Foundation\Tomcat 10.1',
    [ValidateRange(1, 65535)][int]$Port = 8080,
    [switch]$SkipBuild,
    [switch]$Restart,
    [string]$MavenHome
)

$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot

$dotEnv = Join-Path $project '.env'
if (Test-Path -LiteralPath $dotEnv) {
    foreach ($rawLine in Get-Content -LiteralPath $dotEnv -Encoding UTF8) {
        $line = $rawLine.Trim()
        if (-not $line -or $line.StartsWith('#')) { continue }
        $eq = $line.IndexOf('=')
        if ($eq -lt 1) { continue }
        $name = $line.Substring(0, $eq).Trim()
        $value = $line.Substring($eq + 1).Trim()
        if ($value.Length -ge 2 -and (($value.StartsWith('"') -and $value.EndsWith('"')) -or ($value.StartsWith("'") -and $value.EndsWith("'")))) {
            $value = $value.Substring(1, $value.Length - 2)
        }
        if ($name -and -not [Environment]::GetEnvironmentVariable($name, 'Process')) {
            [Environment]::SetEnvironmentVariable($name, $value, 'Process')
        }
    }
}

if (-not $env:ELDERCARE_DB_HOST -and -not $env:ELDERCARE_DB_PORT -and -not $env:ELDERCARE_DB_INSTANCE `
        -and -not (Get-Service 'MSSQLSERVER' -ErrorAction SilentlyContinue) `
        -and (Get-Service 'MSSQL$SQLEXPRESS' -ErrorAction SilentlyContinue)) {
    $env:ELDERCARE_DB_HOST = 'localhost'
    $env:ELDERCARE_DB_INSTANCE = 'SQLEXPRESS'
}
if (-not $env:ELDERCARE_DB_HOST) {
    $env:ELDERCARE_DB_HOST = '127.0.0.1'
}
if (-not $env:ELDERCARE_DB_NAME) {
    $env:ELDERCARE_DB_NAME = 'ElderCareDB_V3_Simple'
}
if (-not $env:ELDERCARE_DB_PORT -and -not $env:ELDERCARE_DB_INSTANCE) {
    $env:ELDERCARE_DB_PORT = '1433'
}
if (-not (Test-Path Env:ELDERCARE_DB_TRUST_CERT)) {
    $env:ELDERCARE_DB_TRUST_CERT = 'true'
}
$dbUserConfigured = -not [string]::IsNullOrWhiteSpace($env:ELDERCARE_DB_USER)
$dbPasswordConfigured = -not [string]::IsNullOrEmpty($env:ELDERCARE_DB_PASSWORD)
if ($dbUserConfigured -ne $dbPasswordConfigured) {
    throw 'Set both ELDERCARE_DB_USER and ELDERCARE_DB_PASSWORD, or leave both unset to use Windows Authentication.'
}

if (-not $PSBoundParameters.ContainsKey('TomcatHome')) {
    $candidates = @()
    if ($env:ELDERCARE_TOMCAT_HOME) { $candidates += $env:ELDERCARE_TOMCAT_HOME }
    $candidates += $TomcatHome
    $candidates += (Get-ChildItem -Path (Join-Path $env:USERPROFILE 'Downloads') -Filter 'apache-tomcat-10.1.*' -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -ExpandProperty FullName)
    $resolvedTomcat = $candidates | Where-Object { $_ -and (Test-Path -LiteralPath (Join-Path $_ 'bin\bootstrap.jar')) } | Select-Object -First 1
    if ($resolvedTomcat) {
        $TomcatHome = $resolvedTomcat
    }
}

$bootstrap = Join-Path $TomcatHome 'bin\bootstrap.jar'
if (-not (Test-Path -LiteralPath $bootstrap)) {
    throw "Tomcat 10.1 was not found at $TomcatHome. Supply -TomcatHome."
}
if ($env:JAVA_HOME) {
    $env:JAVA_HOME = $env:JAVA_HOME.Trim().Trim('"')
}
if (-not $env:JAVA_HOME -or -not (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin\javac.exe'))) {
    $jdk21 = Get-ChildItem -Path (Join-Path $env:USERPROFILE '.jdks') -Directory -ErrorAction SilentlyContinue |
        Where-Object { Test-Path -LiteralPath (Join-Path $_.FullName 'bin\javac.exe') } |
        Select-Object -First 1 -ExpandProperty FullName
    if ($jdk21) {
        $env:JAVA_HOME = $jdk21
    } else {
        $env:JAVA_HOME = Split-Path -Parent (Split-Path -Parent (Get-Command javac.exe).Source)
    }
}

Push-Location $project
try {
    if (-not $SkipBuild) {
        $maven = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
        if (-not $maven) {
            $mavenInstallDirs = @()
            if ($MavenHome) { $mavenInstallDirs += $MavenHome }
            if ($env:MAVEN_HOME) { $mavenInstallDirs += $env:MAVEN_HOME }

            $userMavenRoot = Join-Path $env:USERPROFILE '.m2\tools'
            if (Test-Path -LiteralPath $userMavenRoot) {
                $mavenInstallDirs += Get-ChildItem -LiteralPath $userMavenRoot -Directory -Filter 'apache-maven-*' -ErrorAction SilentlyContinue |
                    Sort-Object Name -Descending |
                    Select-Object -ExpandProperty FullName
            }

            $mavenInstallDirs += @(
                'C:\Program Files\NetBeans-25\netbeans\java\maven',
                'C:\Program Files\NetBeans-17\netbeans\java\maven'
            )
            foreach ($mavenInstallDir in $mavenInstallDirs) {
                $candidateMaven = Join-Path $mavenInstallDir 'bin\mvn.cmd'
                if (Test-Path -LiteralPath $candidateMaven) {
                    $maven = $candidateMaven
                    break
                }
            }
        }
        if (-not $maven -or -not (Test-Path -LiteralPath $maven)) {
            throw 'Maven was not found. Add mvn.cmd to PATH, set MAVEN_HOME, or pass -MavenHome <Maven folder>.'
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
        <Connector address="127.0.0.1" port="$Port" protocol="HTTP/1.1" maxSwallowSize="104857600" />
        <Connector address="::1" port="$Port" protocol="HTTP/1.1" maxSwallowSize="104857600" />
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
