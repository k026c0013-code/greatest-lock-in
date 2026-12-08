<#
.SYNOPSIS
  Reinstall Greatest Lock-in on the phone and grant everything it needs, in one go (ADR-017).

.DESCRIPTION
  Over wireless debugging (no USB cable needed):
    1. pair (only when -PairAddress/-PairCode are given) and connect
    2. install the APK (built with your preset/preset.txt baked in)
    3. WRITE_SECURE_SETTINGS (auto-recovery, ADR-016)
    4. "display over other apps" and "alarms & reminders"
    5. accessibility service ON (appended; other services are kept)
    6. battery optimisation exemption
    7. uninstall guard (device admin with no policies)
    8. open the app once so the preset schedules are restored
  Xiaomi needs Developer options -> "USB debugging (Security settings)" ON (Mi account login).
  HyperOS "Autostart" cannot be set from adb: turn it on in App info by hand.

.EXAMPLE
  # Phone: Developer options -> Wireless debugging -> "Pair device with pairing code"
  .\scripts\restore-phone.ps1 -PairAddress 192.168.137.50:41234 -PairCode 123456 -ConnectAddress 192.168.137.50:39999
.EXAMPLE
  # Already paired before: connect only
  .\scripts\restore-phone.ps1 -ConnectAddress 192.168.137.50:39999
#>
param(
    [string]$PairAddress,
    [string]$PairCode,
    [Parameter(Mandatory = $true)][string]$ConnectAddress,
    [string]$Apk = (Join-Path $PSScriptRoot '..\app\build\outputs\apk\release\app-release.apk'),
    [switch]$SkipInstall
)

$ErrorActionPreference = 'Stop'
$pkg = 'io.github.k026c0013code.gli'
$a11y = "$pkg/$pkg.enforcement.standard.accessibility.GliAccessibilityService"
$admin = "$pkg/$pkg.system.admin.GliDeviceAdminReceiver"
$adb = Join-Path $env:LOCALAPPDATA 'Android\Sdk\platform-tools\adb.exe'
if (-not (Test-Path $adb)) { $adb = 'adb' }

function Invoke-Adb([string[]]$AdbArgs) {
    $out = & $adb @AdbArgs 2>&1 | Out-String
    return @{ Code = $LASTEXITCODE; Out = $out.Trim() }
}
function Invoke-Shell([string]$Cmd) { Invoke-Adb @('-s', $ConnectAddress, 'shell', $Cmd) }
function Write-Step([string]$Name, $Result, [string]$OkPattern = '') {
    $ok = $Result.Code -eq 0 -and ($OkPattern -eq '' -or $Result.Out -match $OkPattern)
    $mark = if ($ok) { 'OK ' } else { 'NG ' }
    Write-Host "[$mark] $Name  $($Result.Out)"
    return $ok
}

if ($PairAddress) {
    if (-not $PairCode) { throw '-PairCode is required with -PairAddress' }
    $r = Invoke-Adb @('pair', $PairAddress, $PairCode)
    if (-not (Write-Step 'pair' $r 'Successfully paired')) { throw 'pairing failed (code expired? use the numbers on the pairing dialog)' }
}
$r = Invoke-Adb @('connect', $ConnectAddress)
if (-not (Write-Step 'connect' $r 'connected to')) { throw 'connect failed (the connect port differs from the pairing port)' }

if (-not $SkipInstall) {
    if (-not (Test-Path $Apk)) { throw "APK not found: $Apk  (build: .\gradlew assembleRelease)" }
    $r = Invoke-Adb @('-s', $ConnectAddress, 'install', '-r', $Apk)
    if (-not (Write-Step 'install' $r 'Success')) { throw 'install failed' }
}

$failed = 0
$r = Invoke-Shell "pm grant $pkg android.permission.WRITE_SECURE_SETTINGS"
if (-not (Write-Step 'WRITE_SECURE_SETTINGS' $r)) { $failed++; Write-Host '   -> Xiaomi: turn on "USB debugging (Security settings)"' }
foreach ($op in 'SYSTEM_ALERT_WINDOW', 'SCHEDULE_EXACT_ALARM') {
    if (-not (Write-Step $op (Invoke-Shell "appops set $pkg $op allow"))) { $failed++ }
}

$cur = (Invoke-Shell 'settings get secure enabled_accessibility_services').Out
$list = @($cur -split ':' | Where-Object { $_ -and $_ -ne 'null' -and $_ -ne $a11y })
$list += $a11y
if (-not (Write-Step 'accessibility list' (Invoke-Shell "settings put secure enabled_accessibility_services '$($list -join ':')'"))) { $failed++ }
if (-not (Write-Step 'accessibility on' (Invoke-Shell 'settings put secure accessibility_enabled 1'))) { $failed++ }

if (-not (Write-Step 'battery exemption' (Invoke-Shell "dumpsys deviceidle whitelist +$pkg"))) { $failed++ }

$r = Invoke-Shell "dpm set-active-admin --user current $admin"
if (-not (Write-Step 'uninstall guard' $r)) {
    if ($r.Out -match 'already') { Write-Host '   -> already active' } else { $failed++ }
}

Write-Step 'open app (restores preset)' (Invoke-Shell "am start -n $pkg/.MainActivity") | Out-Null

Write-Host ''
Write-Host '--- check ---'
Write-Host ('accessibility: ' + (Invoke-Shell 'settings get secure enabled_accessibility_services').Out)
Write-Host ('grant WSS:     ' + ((Invoke-Shell "dumpsys package $pkg").Out -split "`n" | Select-String 'WRITE_SECURE_SETTINGS' | Select-Object -First 1))
Write-Host ('admin:         ' + ((Invoke-Shell 'dumpsys device_policy').Out -split "`n" | Select-String 'GliDeviceAdminReceiver' | Select-Object -First 1))
Write-Host ''
if ($failed -eq 0) {
    Write-Host 'Done. On the phone: App info -> Battery saver = No restrictions (and Autostart ON if your HyperOS still has it). Then check the home screen of GLI.'
} else {
    Write-Host "$failed step(s) failed - see NG lines above."
    exit 1
}
