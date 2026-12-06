<#
Sets up (or removes) the Windows Task Scheduler job that keeps pregen-guard.ps1 running.

  .\install-pregen-guard-task.ps1            create or replace the job
  .\install-pregen-guard-task.ps1 -Remove    delete the job (and stop the guard)

The guard runs as you, hidden, only while you are logged in (the PC auto logs in), like the watcher.
Task Scheduler checks every 5 minutes and starts it again if it is not running, so it comes back
by itself after a reboot or if it ever stops. It never runs twice at the same time.
To switch it off for a while without removing it, create C:\MinecraftServers\pregen-guard.off
#>
param([switch]$Remove)

$taskName = "JewCraft Pregen Guard"

if ($Remove) {
    Stop-ScheduledTask -TaskName $taskName -ErrorAction SilentlyContinue
    Unregister-ScheduledTask -TaskName $taskName -Confirm:$false -ErrorAction SilentlyContinue
    Write-Host "Removed the '$taskName' task." -ForegroundColor Green
    exit 0
}

$script = Join-Path $PSScriptRoot "pregen-guard.ps1"
if (-not (Test-Path $script)) { throw "pregen-guard.ps1 not found next to this script." }

$action = New-ScheduledTaskAction -Execute "powershell.exe" `
    -Argument ('-NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "{0}"' -f $script)
$trigger = New-ScheduledTaskTrigger -Once -At (Get-Date).AddMinutes(1) `
    -RepetitionInterval (New-TimeSpan -Minutes 5) -RepetitionDuration (New-TimeSpan -Days 3650)
$principal = New-ScheduledTaskPrincipal -UserId ("{0}\{1}" -f $env:USERDOMAIN, $env:USERNAME) `
    -LogonType Interactive -RunLevel Limited
# ExecutionTimeLimit of zero means no time limit (the guard runs until stopped).
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew `
    -ExecutionTimeLimit (New-TimeSpan -Seconds 0)

Register-ScheduledTask -TaskName $taskName -Action $action -Trigger $trigger `
    -Principal $principal -Settings $settings -Force | Out-Null

Write-Host "Created the '$taskName' task. It starts in about a minute and keeps running." -ForegroundColor Green
Write-Host "Start it now with:  Start-ScheduledTask -TaskName '$taskName'"
Write-Host "Its log is C:\MinecraftServers\pregen-guard.log"
