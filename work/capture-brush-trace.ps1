param(
    [Parameter(Mandatory)][string]$Serial,
    [ValidateRange(5, 120)][int]$Seconds = 60
)

$ErrorActionPreference = 'Stop'
$adb = Join-Path $PSScriptRoot '.tools/android-sdk/platform-tools/adb.exe'
$package = 'io.github.artcraftandroid.procraft.lab'
if ((& $adb -s $Serial get-state) -ne 'device') { throw 'The selected ADB device is unavailable.' }
$info = & $adb -s $Serial shell dumpsys package $package
if ($LASTEXITCODE -ne 0 -or -not ($info -match '^\s*versionName=.*-brush-trace\s*$')) {
    throw 'The Eon Sanctuary brush-trace build must be installed on the selected device.'
}
$traceId = 'eon-brush-' + [DateTime]::UtcNow.ToString('yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0, 8)
$remote = "/data/misc/perfetto-traces/$traceId.perfetto-trace"
$destination = Join-Path $PSScriptRoot "diagnostics/$traceId.perfetto-trace"
$duration = $Seconds * 1000
$config = @"
buffers { size_kb: 32768 fill_policy: RING_BUFFER }
duration_ms: $duration
data_sources {
  config {
    name: "linux.ftrace"
    ftrace_config {
      atrace_apps: "$package"
      atrace_categories: "gfx"
      drain_period_ms: 250
    }
  }
}
data_sources { config { name: "android.surfaceflinger.frametimeline" } }
"@

try {
    "Recording $Seconds seconds to $traceId"
    $config | & $adb -s $Serial shell -T perfetto --txt -c - -o $remote
    if ($LASTEXITCODE -ne 0) { throw 'Perfetto recording failed.' }
    & $adb -s $Serial pull $remote $destination
    if ($LASTEXITCODE -ne 0 -or (Get-Item -LiteralPath $destination).Length -eq 0) {
        throw 'Perfetto trace could not be copied from the device.'
    }
    Get-Item -LiteralPath $destination
} finally {
    & $adb -s $Serial shell rm -f $remote
}
