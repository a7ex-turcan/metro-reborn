<#
.SYNOPSIS
  Puts sample content on an emulator: six pictures, five contacts, a calendar with three events,
  and a position for the weather. Made-up data only. Safe to run twice.
#>
param(
    [Parameter(Mandatory)][string]$Serial,
    [string]$Adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
)
if ($Serial -notmatch '^emulator-\d+$') { throw 'This only writes to an emulator.' }
function Sh([string]$c) { & $Adb -s $Serial shell $c 2>&1 }

# --- pictures: drawn here, so nothing is downloaded -------------------------------------------
Add-Type -AssemblyName System.Drawing
$dir = Join-Path ([IO.Path]::GetTempPath()) 'metro-reborn-pictures'
New-Item -ItemType Directory -Force $dir | Out-Null
$sets = @(
    @('#1B3A5C', '#F2A65A', '#F7D9A0'), @('#0B3D2E', '#7BC47F', '#E8F3B0'), @('#3A1C4A', '#E0508C', '#FFC6A8'),
    @('#102A43', '#4FB3BF', '#D9F0F2'), @('#4A1D12', '#E2703A', '#F9D8A6'), @('#1D2B45', '#6A7FDB', '#E3E6FF')
)
$i = 0
foreach ($c in $sets) {
    $i++
    $w = 1600; $h = 1200
    $bmp = New-Object System.Drawing.Bitmap $w, $h
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.SmoothingMode = 'AntiAlias'
    $rect = New-Object System.Drawing.Rectangle 0, 0, $w, $h
    $sky = New-Object System.Drawing.Drawing2D.LinearGradientBrush $rect, ([System.Drawing.ColorTranslator]::FromHtml($c[2])), ([System.Drawing.ColorTranslator]::FromHtml($c[1])), 90
    $g.FillRectangle($sky, $rect)
    $g.FillEllipse((New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(200, 255, 255, 255))), 300 + 150 * $i, 180, 220, 220)
    $far = New-Object System.Drawing.SolidBrush ([System.Drawing.Color]::FromArgb(170, [System.Drawing.ColorTranslator]::FromHtml($c[0])))
    $near = New-Object System.Drawing.SolidBrush ([System.Drawing.ColorTranslator]::FromHtml($c[0]))
    $pts = @(); for ($x = 0; $x -le $w; $x += 80) { $pts += New-Object System.Drawing.PointF $x, (640 + 110 * [Math]::Sin(($x / 260.0) + $i)) }
    $pts += New-Object System.Drawing.PointF $w, $h; $pts += New-Object System.Drawing.PointF 0, $h
    $g.FillPolygon($far, [System.Drawing.PointF[]]$pts)
    $pts = @(); for ($x = 0; $x -le $w; $x += 80) { $pts += New-Object System.Drawing.PointF $x, (860 + 90 * [Math]::Cos(($x / 190.0) + 2 * $i)) }
    $pts += New-Object System.Drawing.PointF $w, $h; $pts += New-Object System.Drawing.PointF 0, $h
    $g.FillPolygon($near, [System.Drawing.PointF[]]$pts)
    $g.Dispose()
    $bmp.Save((Join-Path $dir ("hills-{0:d2}.jpg" -f $i)), [System.Drawing.Imaging.ImageFormat]::Jpeg)
    $bmp.Dispose()
}
Sh 'mkdir -p /sdcard/Pictures/Hills' | Out-Null
Get-ChildItem $dir -Filter *.jpg | ForEach-Object { & $Adb -s $Serial push $_.FullName "/sdcard/Pictures/Hills/$($_.Name)" 2>&1 | Out-Null }
Sh 'content call --uri content://media --method scan_volume --arg external_primary' | Out-Null
Write-Host "pictures: $((Sh 'ls /sdcard/Pictures/Hills' | Measure-Object).Count)"

# --- contacts: the first three are favourites -------------------------------------------------
$people = @(@('Ana Pop', '5550101', 1), @('Daniel Rusu', '5550102', 1), @('Maria Ionescu', '5550103', 1), @('Victor Stan', '5550104', 0), @('Irina Dobre', '5550105', 0))
if ("$(Sh 'content query --uri content://com.android.contacts/raw_contacts --projection _id')" -notmatch '_id=') {
    foreach ($p in $people) {
        Sh 'content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:' | Out-Null
        $id = ((Sh 'content query --uri content://com.android.contacts/raw_contacts --projection _id --sort "_id DESC"') | Select-Object -First 1) -replace '.*_id=(\d+).*', '$1'
        Sh "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'$($p[0])'" | Out-Null
        Sh "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$id --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:$($p[1]) --bind data2:i:2" | Out-Null
        if ($p[2] -eq 1) { Sh "content update --uri content://com.android.contacts/raw_contacts --bind starred:i:1 --where '_id=$id'" | Out-Null }
    }
}
Write-Host "contacts: $((Sh 'content query --uri content://com.android.contacts/contacts --projection display_name' | Select-String 'display_name=').Count)"

# --- calendar: events an hour, four hours and a day from now ----------------------------------
if ("$(Sh 'content query --uri content://com.android.calendar/calendars --projection _id:account_name')" -notmatch 'account_name=demo') {
    Sh "content insert --uri 'content://com.android.calendar/calendars?caller_is_syncadapter=true&account_name=demo&account_type=LOCAL' --bind account_name:s:demo --bind account_type:s:LOCAL --bind name:s:demo --bind calendar_displayName:s:Demo --bind calendar_color:i:-14712608 --bind calendar_access_level:i:700 --bind ownerAccount:s:demo --bind visible:i:1 --bind sync_events:i:1 --bind calendar_timezone:s:UTC" | Out-Null
}
$calId = ((Sh 'content query --uri content://com.android.calendar/calendars --projection _id:account_name') | Select-String 'account_name=demo' | Select-Object -First 1) -replace '.*_id=(\d+).*', '$1'
$now = [int64]((Sh 'date +%s') | Select-Object -First 1) * 1000
$hour = 3600000
# "content insert" cannot take a value with a colon in it, so no meeting link here.
$events = @(
    @('standup', ($now + 1 * $hour), ($now + 1.5 * $hour), 'room 4'),
    @('lunch with ana', ($now + 4 * $hour), ($now + 5 * $hour), 'Piata Unirii 1, Cluj-Napoca'),
    @('design review', ($now + 26 * $hour), ($now + 27 * $hour), '')
)
Sh "content delete --uri content://com.android.calendar/events --where 'calendar_id=$calId'" | Out-Null
foreach ($ev in $events) {
    Sh "content insert --uri content://com.android.calendar/events --bind calendar_id:i:$calId --bind title:s:'$($ev[0])' --bind dtstart:l:$([int64]$ev[1]) --bind dtend:l:$([int64]$ev[2]) --bind eventTimezone:s:UTC --bind eventLocation:s:'$($ev[3])'" | Out-Null
}
Write-Host "events: $((Sh 'content query --uri content://com.android.calendar/events --projection title' | Select-String 'title=').Count)"

# --- a position, for the weather tile ---------------------------------------------------------
& $Adb -s $Serial emu geo fix 23.59 46.77 | Out-Null
# The emulator's keyboard otherwise opens a stylus tutorial over the search screen.
Sh 'settings put secure stylus_handwriting_enabled 0' | Out-Null
