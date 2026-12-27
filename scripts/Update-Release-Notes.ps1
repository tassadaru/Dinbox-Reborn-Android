# Puts the texts from docs\release-notes\<version>.md on the matching GitHub release pages
# (v<version>) of tassadaru/Dinbox-Reborn-Android, and sets each release title.
# Run it after you published a release with its APK. Every file in docs\release-notes is picked up by itself.
# Uses the GitHub CLI (gh) with YOUR GitHub login. Nothing is changed until you answer y.
$ErrorActionPreference = 'Continue'     # 'Stop' would end the script on any message gh writes to stderr (Windows PowerShell 5.1)
try { [Console]::OutputEncoding = [Text.Encoding]::UTF8; $OutputEncoding = [Text.Encoding]::UTF8 } catch { }
$Repo  = 'tassadaru/Dinbox-Reborn-Android'
$Notes = Join-Path (Split-Path $PSScriptRoot -Parent) 'docs\release-notes'
Write-Host "`n=== Update the GitHub release texts of $Repo ===`n" -ForegroundColor Cyan

if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
    Write-Host 'The GitHub CLI (gh) is not installed.' -ForegroundColor Yellow
    Write-Host 'Install it with:  winget install --id GitHub.cli   (or from https://cli.github.com)'
    Write-Host 'Then close this window and run this script again.'
    Read-Host 'Press Enter to close'; exit 1
}
& gh auth status 2>$null | Out-Null
if ($LASTEXITCODE -ne 0) {
    Write-Host 'Log in to GitHub first (a browser window opens):' -ForegroundColor Yellow
    & gh auth login --hostname github.com --web
    if ($LASTEXITCODE -ne 0) { Read-Host 'Login failed. Press Enter to close'; exit 1 }
}

$files = @(Get-ChildItem $Notes -Filter '*.md' -ErrorAction SilentlyContinue | Sort-Object { [regex]::Replace($_.BaseName, '\d+', { param($m) $m.Value.PadLeft(6, '0') }) })
if (-not $files) { Write-Host "No files in $Notes" -ForegroundColor Red; Read-Host 'Press Enter to close'; exit 1 }

$plan = @(); $problems = 0
foreach ($f in $files) {
    $tag  = "v$($f.BaseName)"
    # UTF8: Windows PowerShell 5.1 otherwise reads the file as ANSI and garbles Romanian letters in the title
    $text = [IO.File]::ReadAllText($f.FullName, [Text.Encoding]::UTF8)
    $title = if ($text -match '(?m)^\*\*(Dinbox Reborn [^*\r\n]+)\*\*') { $Matches[1] } else { "Dinbox Reborn Android $($f.BaseName)" }

    $json = (& gh release view $tag --repo $Repo --json assets 2>$null) -join "`n"
    if ($LASTEXITCODE -ne 0) { Write-Host "SKIPPED $tag - no such release on GitHub yet" -ForegroundColor Yellow; continue }

    # The app finds and checks its updates by the hidden line at the end of the text: it must fit the uploaded APK.
    $apk  = @((ConvertFrom-Json $json).assets | Where-Object { $_.name -match '^Dinbox-.*\.apk$' }) | Select-Object -First 1
    $want = if ($text -match 'dinbox-reborn-update\s+versionCode=\d+\s+sha256=([0-9a-fA-F]{64})') { $Matches[1].ToLower() } else { '' }
    $check = 'OK'
    if (-not $apk) { $check = 'no Dinbox-*.apk on the release' }
    elseif (-not $want) { $check = 'update line missing in the text' }
    elseif (-not $apk.digest) { $check = 'not checked (old gh version)' }
    elseif ($apk.digest -ne "sha256:$want") { $check = 'ANOTHER APK than in the text' }
    if ($check -ne 'OK' -and $check -notlike 'not checked*') { $problems++ }
    $plan += [pscustomobject]@{ Tag = $tag; Title = $title; APK = $check; File = $f.FullName }
}
if (-not $plan) { Write-Host "`nNothing to update. Publish the release first, then run this again." -ForegroundColor Yellow; Read-Host 'Press Enter to close'; exit 0 }
$plan | Format-Table Tag, Title, APK -AutoSize | Out-String -Width 200 | Write-Host
if ($problems) { Write-Host "Check the APK column first: with a wrong or missing APK, phones can't install that update.`n" -ForegroundColor Red }
$a = Read-Host "Replace the text and title of these $($plan.Count) release(s) on GitHub? (y/N)"
if ($a -notmatch '^[yY]') { Write-Host 'Cancelled. Nothing was changed.' -ForegroundColor Yellow; Read-Host 'Press Enter to close'; exit 0 }

$failed = 0
foreach ($p in $plan) {
    & gh release edit $p.Tag --repo $Repo --title $p.Title --notes-file $p.File | Out-Null
    if ($LASTEXITCODE -eq 0) { Write-Host "OK      $($p.Tag)" -ForegroundColor Green }
    else { Write-Host "FAILED  $($p.Tag)" -ForegroundColor Red; $failed++ }
}
if ($failed -eq 0) { Write-Host "`nDone: https://github.com/$Repo/releases" -ForegroundColor Green }
Read-Host 'Press Enter to close'
