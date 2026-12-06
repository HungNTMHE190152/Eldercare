param([switch]$Restart)

$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$email = (Read-Host 'Gmail address used to send OTP').Trim()
if ($email -notmatch '^[^\s@]+@[^\s@]+\.[^\s@]+$') {
    throw 'Enter the full Google account email address.'
}
do {
    $password = Read-Host 'Google app password (hidden, Ctrl+C cancels)' -AsSecureString
    $credential = [pscredential]::new($email, $password)
    $normalized = $credential.GetNetworkCredential().Password -replace '[\s\p{Cf}]', ''
    $isValid = $normalized -cmatch '^[A-Za-z]{16}$'
    if (-not $isValid) {
        Write-Warning "Received $($normalized.Length) characters after removing spaces. Google app passwords contain exactly 16 letters. Try pasting again."
    }
    Remove-Variable -Name normalized
} until ($isValid)
$dataDir = Join-Path $project 'data'
New-Item -ItemType Directory -Path $dataDir -Force | Out-Null
$credential | Export-Clixml -LiteralPath (Join-Path $dataDir 'local-smtp.xml')
Write-Host 'Gmail settings saved for this Windows account.'
if ($Restart) {
    & (Join-Path $PSScriptRoot 'run-local.ps1') -Restart
} else {
    Write-Host 'Restart ElderCare to apply.'
}
