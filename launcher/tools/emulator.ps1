<#
.SYNOPSIS
  Starts the metro reborn emulator, puts the launcher on it and makes it the home screen.

.DESCRIPTION
  Uses the emulator that is already running, or starts the "metro_reborn" one (and creates it
  the first time). Only ever talks to an emulator, never to a phone plugged in over USB.

.EXAMPLE
  .\tools\emulator.ps1
  Start the emulator, build the launcher, install it, go to the home screen.

.EXAMPLE
  .\tools\emulator.ps1 -Sample -Allow
  Also add sample events, contacts and pictures, start the pretend music player, and allow
  everything the launcher asks for, so every tile has something to show.

.EXAMPLE
  .\tools\emulator.ps1 -Fresh
  Wipe the launcher's own data and take its permissions back, to see first run as on a new phone.
#>
param(
    [switch]$Fresh,
    [switch]$Sample,
    [switch]$Allow,
    [switch]$NoBuild
)
$ErrorActionPreference = 'Stop'

$root = Split-Path $PSScriptRoot -Parent
$sdk = if ($env:ANDROID_HOME) { $env:ANDROID_HOME } else { "$env:LOCALAPPDATA\Android\Sdk" }
if (-not $env:JAVA_HOME) {
    $scoopJdk = "$env:USERPROFILE\scoop\apps\temurin21-jdk\current"
    if (Test-Path $scoopJdk) { $env:JAVA_HOME = $scoopJdk } else { throw 'Set JAVA_HOME to a JDK 17 or newer.' }
}
$env:ANDROID_HOME = $sdk
$env:ANDROID_SDK_ROOT = $sdk
$adb = "$sdk\platform-tools\adb.exe"
$emulator = "$sdk\emulator\emulator.exe"
$avd = 'metro_reborn'
$image = 'system-images;android-36;google_apis_playstore;x86_64'
$pkg = 'io.github.a7exturcan.metroreborn'

function Get-EmulatorSerial {
    (& $adb devices) | ForEach-Object { if ($_ -match '^(emulator-\d+)\s+device') { $Matches[1] } } | Select-Object -First 1
}

# --- the emulator ---------------------------------------------------------------------------
$serial = Get-EmulatorSerial
if (-not $serial) {
    if (-not ((& $emulator -list-avds) -contains $avd)) {
        Write-Host "Creating the $avd emulator (Pixel 8, Android 16)..."
        if (-not (Test-Path "$sdk\system-images\android-36\google_apis_playstore\x86_64")) {
            # This sdkmanager wants "/" between the parts of a package name.
            & "$sdk\cmdline-tools\latest\bin\sdkmanager.bat" "--sdk_root=$sdk" ($image -replace ';', '/')
        }
        # avdmanager wants ";", which cmd would split on unless the line comes from a file.
        $cmd = Join-Path ([IO.Path]::GetTempPath()) 'metro-reborn-create-avd.cmd'
        Set-Content $cmd "@echo no | `"$sdk\cmdline-tools\latest\bin\avdmanager.bat`" create avd -n $avd -k `"$image`" -d pixel_8 --force"
        cmd /c $cmd | Out-Null
        Remove-Item $cmd
        $config = "$env:USERPROFILE\.android\avd\$avd.avd\config.ini"
        (Get-Content $config) -replace '^hw\.keyboard\s*=.*', 'hw.keyboard=yes' -replace '^hw\.ramSize\s*=.*', 'hw.ramSize=4096' | Set-Content $config
    }
    Write-Host 'Starting the emulator...'
    Start-Process $emulator -ArgumentList '-avd', $avd, '-no-boot-anim', '-netdelay', 'none', '-netspeed', 'full' -WindowStyle Minimized
    $waited = 0
    while (-not ($serial = Get-EmulatorSerial)) {
        Start-Sleep -Seconds 2
        $waited += 2
        if ($waited -gt 180) { throw 'The emulator did not come up within three minutes.' }
    }
}
while ("$(& $adb -s $serial shell getprop sys.boot_completed 2>$null)".Trim() -ne '1') { Start-Sleep -Seconds 2 }
Write-Host "Emulator ready: $serial"

# --- build and install ----------------------------------------------------------------------
if (-not $NoBuild) {
    Write-Host 'Building...'
    & "$root\gradlew.bat" -p $root :app:assembleDebug :demoplayer:assembleDebug --console=plain -q
    if ($LASTEXITCODE -ne 0) { throw 'The build failed.' }
}
# Installing the pretend player stops it: remember whether it was playing, to start it again.
$wasPlaying = "$(& $adb -s $serial shell pidof "$pkg.demoplayer" 2>$null)".Trim()
& $adb -s $serial install -r "$root\app\build\outputs\apk\debug\app-debug.apk" | Select-Object -Last 1
& $adb -s $serial install -r "$root\demoplayer\build\outputs\apk\debug\demoplayer-debug.apk" | Select-Object -Last 1

if ($Fresh) {
    & $adb -s $serial shell pm clear $pkg | Out-Null
    # Clearing takes the permissions back, but not notification access: take that back too.
    & $adb -s $serial shell cmd notification disallow_listener "$pkg/$pkg.data.NotificationListener" | Out-Null
    Write-Host 'Launcher data wiped: first run will show.'
}

if ($Sample) {
    & "$PSScriptRoot\seed-emulator.ps1" -Serial $serial -Adb $adb
    & $adb -s $serial shell pm grant "$pkg.demoplayer" android.permission.POST_NOTIFICATIONS
}
if ($Sample -or $wasPlaying) {
    & $adb -s $serial shell am start -n "$pkg.demoplayer/.PlayerActivity" | Out-Null
    Start-Sleep -Seconds 2
}

if ($Allow) {
    foreach ($p in 'READ_CALENDAR', 'READ_CONTACTS', 'READ_MEDIA_IMAGES', 'CALL_PHONE', 'ACCESS_COARSE_LOCATION') {
        & $adb -s $serial shell pm grant $pkg "android.permission.$p"
    }
    & $adb -s $serial shell cmd notification allow_listener "$pkg/$pkg.data.NotificationListener"
}

# --- home screen ----------------------------------------------------------------------------
& $adb -s $serial shell cmd package set-home-activity "$pkg/.LauncherActivity" | Out-Null
& $adb -s $serial shell input keyevent KEYCODE_HOME
Write-Host 'metro reborn is the home screen. Swipe right for the stage, left for all apps, pull down to search.'
