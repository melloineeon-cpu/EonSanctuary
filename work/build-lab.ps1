param (
    [Parameter(Mandatory)][ValidateSet('procraft','reveriepaint')][string]$App,
    # Perfetto brush markers in the native library; the version name gains -queue-brush-trace.
    [switch]$BrushTrace,
    # The trial wet-pass budget on top of the markers; the version name gains -wet-budget-brush-trace.
    [switch]$WetBudgetTrial
)
$ErrorActionPreference = 'Stop'
if ($WetBudgetTrial -and -not $BrushTrace) { throw 'The wet budget trial requires -BrushTrace.' }
if (($BrushTrace -or $WetBudgetTrial) -and $App -ne 'procraft') { throw 'Brush tracing is wired only for procraft.' }
$root = $PSScriptRoot
# Tools live beside the script (work\.tools); the old machine path is the fallback.
$tools = Join-Path $PSScriptRoot '.tools'
if (-not (Test-Path -LiteralPath $tools)) { $tools = 'C:\Users\mello\Documents\ChatGPT\1D43~1\work\.tools' }
$sources = Join-Path $root 'sources'
$env:JAVA_HOME = 'C:/Program Files/Android/Android Studio/jbr'
$env:ANDROID_HOME = Join-Path $tools 'android-sdk'
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:ANDROID_USER_HOME = Join-Path $tools 'android-user'
$env:GRADLE_USER_HOME = Join-Path $tools 'gradle-user'
$env:PATH = "$env:JAVA_HOME/bin;$env:PATH"
$gradleOptions = @(
    '--no-daemon', '--console=plain', '--max-workers=2',
    '-Pandroid.overridePathCheck=true',
    '-Pkotlin.compiler.execution.strategy=in-process'
)
$gradleLocations = @()
if ($App -eq 'procraft') {
    $env:RUSTUP_HOME = Join-Path $tools 'rustup'
    $env:CARGO_HOME = Join-Path $tools 'cargo'
    $env:CARGO_TARGET_DIR = Join-Path $tools 'procraft-rust-build'
    $env:CARGO_BUILD_JOBS = '4'
    $env:CARGO = Join-Path $env:CARGO_HOME 'bin/cargo.exe'
    # LLVM handles the Windows paths with Cyrillic components passed by rustc.
    $rustc = Join-Path $env:CARGO_HOME 'bin/rustc.exe'
    $rustSysroot = (& $rustc --print sysroot).Trim()
    if ($LASTEXITCODE -ne 0) { throw 'Rust toolchain is unavailable.' }
    # Only the ASCII toolchain name is taken from rustc output: Windows PowerShell
    # can decode the Unicode parent directories incorrectly.
    $toolchainName = Split-Path -Leaf $rustSysroot
    $linker = Join-Path $env:RUSTUP_HOME "toolchains/$toolchainName/lib/rustlib/x86_64-pc-windows-gnu/bin/rust-lld.exe"
    if (-not (Test-Path -LiteralPath $linker)) { throw "Rust linker is unavailable: $linker" }
    # rustc expands the sysroot to a Unicode path; the GNU host linker needs its short Windows path.
    Add-Type -TypeDefinition 'using System; using System.Runtime.InteropServices; using System.Text; public static class EonShortPath { [DllImport("kernel32.dll", CharSet=CharSet.Unicode, SetLastError=true)] public static extern uint GetShortPathName(string path, StringBuilder output, uint length); }'
    $buffer = New-Object System.Text.StringBuilder 32768
    $length = [EonShortPath]::GetShortPathName($linker, $buffer, $buffer.Capacity)
    if ($length -eq 0 -or $length -ge $buffer.Capacity -or $buffer.ToString() -match '[^\x00-\x7F]') {
        throw 'Cannot get an ASCII short path for the Rust linker. Enable Windows 8.3 names for this path or move the toolchain to an ASCII-only location.'
    }
    $env:CARGO_TARGET_X86_64_PC_WINDOWS_GNU_LINKER = $buffer.ToString()
    $hostLibraries = Join-Path (Split-Path (Split-Path $buffer.ToString())) 'lib\self-contained'
    if (-not (Test-Path -LiteralPath (Join-Path $hostLibraries 'crt2.o'))) {
        throw "Rust host libraries are unavailable: $hostLibraries"
    }
    $env:EON_RUST_HOST_LIBRARIES = $hostLibraries
    $wrapperSource = Join-Path $root 'rustc-host-link.cs'
    $wrapperHash = (Get-FileHash -LiteralPath $wrapperSource).Hash.Substring(0, 16)
    $wrapperDirectory = Join-Path $root 'artifacts'
    New-Item -ItemType Directory -Force -Path $wrapperDirectory | Out-Null
    $env:RUSTC_WRAPPER = Join-Path $wrapperDirectory "rustc-host-link-$wrapperHash.exe"
    if (-not (Test-Path -LiteralPath $env:RUSTC_WRAPPER)) {
        $csc = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319\csc.exe'
        & $csc /nologo /target:exe "/out:$env:RUSTC_WRAPPER" $wrapperSource
        if ($LASTEXITCODE -ne 0) { throw 'Could not compile the Windows Rust helper.' }
    }
    $cargoNdkDir = Join-Path $tools 'ndk-cargo/cargo-ndk-x86_64-pc-windows-msvc-v4.1.2'
    $env:PATH = "$env:CARGO_HOME/bin;$cargoNdkDir;$tools/host-bin;$env:PATH"
    $options = @('-Pprocraft.abis=arm64-v8a')
    if ($BrushTrace) { $options += '-Pprocraft.brushTrace=true' }
    if ($WetBudgetTrial) { $options += '-Pprocraft.wetBudgetTrial=true' }
    $project = Join-Path $sources 'procraft/android'
} else {
    $options = @('-PappIdSuffix=.lab', '-Ptelemetry=false')
    $project = 'C:\Users\mello\Documents\ChatGPT\1D43~1\work\sources\reveriepaint'
    $gradleLocations += Join-Path $tools 'gradle-9.5.0-all/gradle-9.5.0/bin/gradle.bat'
}
$gradleLocations += Join-Path $tools 'gradle-9.5.1-bin/gradle-9.5.1/bin/gradle.bat'
$gradleLocations += Join-Path $tools 'gradle-shared/gradle-9.5.1/bin/gradle.bat'
$gradle = $gradleLocations | Where-Object { Test-Path -LiteralPath $_ } | Select-Object -First 1
if (-not $gradle) { throw 'No verified Gradle distribution has been extracted yet.' }
if (-not (Test-Path "$project/gradle.properties")) { throw "Source checkout is unavailable: $project" }
$task = ':app:assembleRelease'
Set-Location -LiteralPath $project
& $gradle -p $project $task @options @gradleOptions
exit $LASTEXITCODE
