param (
    [Parameter(Mandatory)][ValidateSet('procraft','reveriepaint')][string]$App,
    [ValidatePattern('^[A-Za-z0-9-]+\.apk$')][string]$ArtifactName
)
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$sdk = 'C:\Users\mello\Documents\ChatGPT\1D43~1\work\.tools\android-sdk'
$env:JAVA_HOME = 'C:/Program Files/Android/Android Studio/jbr'
$env:PATH = "$env:JAVA_HOME/bin;$env:PATH"
$buildTools = Join-Path $sdk 'build-tools/37.0.0'
$artifacts = @{
    procraft = @{
        directory = 'sources/procraft/android/app/build/outputs/apk/release'
        id = 'io.github.artcraftandroid.procraft.lab'
        label = 'Eon Sanctuary'
        lib = 'libprocraft_core.so'
        name = 'Eon-Sanctuary-arm64.apk'
    }
    reveriepaint = @{
        directory = 'sources/reveriepaint/app/build/outputs/apk/release'
        id = 'com.reverie.paint.lab'
        label = 'ReveriePaint Lab'
        lib = 'libreverie_jni.so'
        name = 'ReveriePaint-Lab-arm64.apk'
    }
}
$expected = $artifacts[$App]
$apk = @(Get-ChildItem -LiteralPath (Join-Path $root $expected.directory) -Filter '*.apk')
if ($apk.Count -ne 1) { throw "Expected exactly one release APK for $App, found $($apk.Count)." }
$apkPath = Join-Path $root "$($expected.directory)/$($apk[0].Name)"
Push-Location -LiteralPath $apk[0].DirectoryName
try {
    # Some Android tools cannot open an absolute Windows path with non-ASCII characters.
    $apkName = $apk[0].Name
    $badging = & "$buildTools/aapt.exe" dump badging $apkName
    if ($LASTEXITCODE -ne 0) { throw "Could not inspect package manifest for $App." }
    $badging | Select-String "^package:|^sdkVersion:|^targetSdkVersion:|^application-label:|^launchable-activity:|^native-code:"
    if ($badging -notcontains "application-label:'$($expected.label)'") {
        throw "Incorrect display name for $App."
    }
    if (-not ($badging | Select-String "^package: name='$([Regex]::Escape($expected.id))'") -or
        -not ($badging | Select-String '^launchable-activity:') -or
        -not ($badging | Select-String "^native-code:\s+'arm64-v8a'\s*$")) {
        throw "Incorrect package name, launch activity or ABI for $App."
    }
    & "$buildTools/apksigner.bat" verify --verbose --print-certs $apkName
    if ($LASTEXITCODE -ne 0) { throw "Android signature verification failed for $App." }
    & "$buildTools/zipalign.exe" -c -P 16 4 $apkName
    if ($LASTEXITCODE -ne 0) { throw "Android alignment verification failed for $App." }
    @"
from zipfile import ZipFile
import sys
apk, expected = sys.argv[1:]
with ZipFile(apk) as archive:
    error = archive.testzip()
    if error:
        raise RuntimeError(f'Invalid APK ZIP entry: {error}')
    with archive.open(f'lib/arm64-v8a/{expected}') as library:
        header = library.read(20)
    if header[:6] != b'\x7fELF\x02\x01' or header[18:20] != b'\xb7\x00':
        raise RuntimeError(f'The native library is not an AArch64 ELF: {expected}')
    print(f'APK archive and AArch64 library both verified: {expected}')
"@ | python - $apkName $expected.lib
    if ($LASTEXITCODE -ne 0) { throw "APK archive or native library failed inspection for $App." }
} finally {
    Pop-Location
}
$delivery = Join-Path $root 'artifacts'
New-Item -ItemType Directory -Path $delivery -Force | Out-Null
$destination = Join-Path $delivery $(if ($ArtifactName) { $ArtifactName } else { $expected.name })
if (Test-Path -LiteralPath $destination) { throw "Deliverable already exists: $destination" }
Copy-Item -LiteralPath $apkPath -Destination $destination
Get-FileHash -LiteralPath $destination -Algorithm SHA256 | Format-List
