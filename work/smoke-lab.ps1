param (
    [Parameter(Mandatory)][ValidateSet('procraft','reveriepaint')][string]$App,
    [ValidatePattern('^[A-Za-z0-9-]+\.apk$')][string]$ArtifactName
)
$ErrorActionPreference = 'Stop'
$adb = 'C:/Users/mello/Documents/ChatGPT/1D43~1/work/.tools/android-sdk/platform-tools/adb.exe'
$target = 'emulator-5574'
$root = 'C:/Users/mello/Documents/Codex/2026-12-04/referenced-chatgpt-conversation-this-is-an/outputs'
$items = @{
    procraft = @('Eon-Sanctuary-arm64.apk', 'io.github.artcraftandroid.procraft.lab')
    reveriepaint = @('ReveriePaint-Lab-arm64.apk', 'com.reverie.paint.lab')
}
$file, $package = $items[$App]
if ($ArtifactName) { $file = $ArtifactName }
if ((& $adb -s $target emu avd name) -notcontains 'Artist_Lab_API36') {
    throw 'The requested ADB target is not the isolated project emulator.'
}
if ((& $adb -s $target shell getprop sys.boot_completed) -ne '1') { throw 'The project emulator has not finished booting.' }
& $adb -s $target shell cmd connectivity airplane-mode enable
if ($LASTEXITCODE -ne 0 -or (& $adb -s $target shell settings get global airplane_mode_on) -ne '1') {
    throw 'Could not put the isolated emulator into airplane mode.'
}
$install = & $adb -s $target install -r (Join-Path $root $file)
$install
if ($LASTEXITCODE -ne 0 -or $install -notcontains 'Success') { throw "Installation failed for $App." }
& $adb -s $target shell wm dismiss-keyguard | Out-Null
$component = (& $adb -s $target shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER $package | Select-Object -Last 1).Trim()
if (-not $component.StartsWith("$package/")) { throw "No launcher activity for $App." }
$started = & $adb -s $target shell am start -W -n $component -a android.intent.action.MAIN -c android.intent.category.LAUNCHER
$started
if ($LASTEXITCODE -ne 0 -or $started -notcontains 'Status: ok') { throw "Launch failed for $App." }
Start-Sleep -Seconds 3
$appPid = & $adb -s $target shell pidof $package
if ($LASTEXITCODE -ne 0 -or -not $appPid) { throw "$App closed after launch." }
$activity = & $adb -s $target shell dumpsys activity activities | Select-String -SimpleMatch $package | Select-Object -First 4
if (-not $activity) { throw "No visible activity for $App." }
"Started offline: $component (PID $appPid)"
$activity
