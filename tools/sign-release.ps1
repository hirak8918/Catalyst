# Run after :app:assembleRelease on the Windows account that owns the signing key.
[CmdletBinding()]
param(
    [string] $Sdk = "$env:LOCALAPPDATA\Android\Sdk",
    [string] $KeyDirectory = "$HOME\.android\catalyst-release",
    [string] $OutputDirectory = "",
    [switch] $CreateKey
)
$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$key = Join-Path $KeyDirectory 'catalyst.p12'
$passwordFile = Join-Path $KeyDirectory 'password.dpapi'
$signer = Join-Path $Sdk 'build-tools\37.0.0\apksigner.bat'
$unsigned = Join-Path $root 'app\build\outputs\apk\release\app-release-unsigned.apk'
$out = if ($OutputDirectory) { $OutputDirectory } else { Join-Path $root 'dist' }
$apk = Join-Path $out 'Catalyst.apk'
if (!(Test-Path -LiteralPath $unsigned)) { throw 'Build the release APK first.' }
if (!(Test-Path -LiteralPath $signer)) { throw 'Install Android SDK Build Tools 37.0.0.' }

try {
    if ($CreateKey) {
        if (Test-Path -LiteralPath $KeyDirectory) { throw 'Key directory already exists. Omit -CreateKey to reuse it.' }
        New-Item -ItemType Directory -Path $KeyDirectory | Out-Null
        $bytes = New-Object byte[] 32
        $random = [Security.Cryptography.RandomNumberGenerator]::Create()
        $random.GetBytes($bytes)
        $random.Dispose()
        $env:CATALYST_SIGN_PASS = [Convert]::ToBase64String($bytes)
        ConvertTo-SecureString $env:CATALYST_SIGN_PASS -AsPlainText -Force |
            ConvertFrom-SecureString | Set-Content -LiteralPath $passwordFile
        keytool -genkeypair -keystore $key -storetype PKCS12 -alias catalyst -keyalg RSA -keysize 3072 -validity 10000 -dname 'CN=Catalyst' -storepass:env CATALYST_SIGN_PASS
        if ($LASTEXITCODE) { throw 'Could not create signing key.' }
    } else {
        $secret = Get-Content -LiteralPath $passwordFile | ConvertTo-SecureString
        $env:CATALYST_SIGN_PASS = [System.Net.NetworkCredential]::new('', $secret).Password
    }
    New-Item -ItemType Directory -Force -Path $out | Out-Null
    & $signer sign --ks $key --ks-key-alias catalyst --ks-pass env:CATALYST_SIGN_PASS --out $apk $unsigned
    if ($LASTEXITCODE) { throw 'Signing failed.' }
    & $signer verify --verbose $apk
    if ($LASTEXITCODE) { throw 'Signature verification failed.' }
} finally {
    $env:CATALYST_SIGN_PASS = $null
}
