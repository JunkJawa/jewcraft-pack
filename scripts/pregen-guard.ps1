<#
JewCraft pregen guard (Windows PowerShell 5.1 or newer)

Lets the Chunksmith world generation run only while nobody is playing.
  someone online                         -> sends "cs pause"     (within about 15 seconds)
  nobody online for 5 minutes in a row   -> sends "cs continue"  (picks up the saved run)

It never starts a new run, never changes Chunksmith settings, never restarts anything.
If there is no saved run, the server just answers "No tasks to continue" and nothing happens.
It sends commands the same way watch-server.ps1 does (Crafty key from settings.local.ps1) and
counts players the same way (a status ping on the game port, like the server list does).

Switch it off without uninstalling: create an empty file C:\MinecraftServers\pregen-guard.off
(delete it to switch the guard back on). Its log is C:\MinecraftServers\pregen-guard.log

Usage (PowerShell, from the scripts folder):
  .\pregen-guard.ps1                 run forever (this is what Task Scheduler does)
  .\pregen-guard.ps1 -DryRun         run forever, but only log what it would send
  .\pregen-guard.ps1 -Once -DryRun   one check, print what it sees and would do, then stop

Written 6 Dec 2026 for Chunksmith 4.9.0 on NeoForge 1.21.1.
#>
param(
    [switch]$DryRun,
    [switch]$Once
)

$ErrorActionPreference = "Stop"
. (Join-Path $PSScriptRoot "settings.ps1")
$localSettings = Join-Path $PSScriptRoot "settings.local.ps1"
if (Test-Path $localSettings) { . $localSettings }

# Defaults (override any of these in settings.local.ps1)
if (-not $CraftyUrl)         { $CraftyUrl = "https://localhost:8443" }
if (-not $GuardPollSeconds)  { $GuardPollSeconds = 15 }   # how often to count players
if (-not $GuardEmptyMinutes) { $GuardEmptyMinutes = 5 }   # server must be empty this long before generation continues

$LogFile = Join-Path $Root "pregen-guard.log"
$OffFlag = Join-Path $Root "pregen-guard.off"
$ServerLog = Join-Path $ServerDir "logs\latest.log"

function Log([string]$msg) {
    $line = "{0}  {1}{2}" -f (Get-Date).ToString("yyyy-MM-dd HH:mm:ss"), $(if ($DryRun) { "[dry run] " } else { "" }), $msg
    Write-Host $line
    if (-not $DryRun) {
        try { Add-Content -Path $LogFile -Value $line -Encoding ASCII } catch { }
    }
}

function Get-Prop([string]$file, [string]$key, [string]$default) {
    if (Test-Path $file) {
        $m = Select-String -Path $file -Pattern ("^\s*" + [regex]::Escape($key) + "\s*=(.*)$") | Select-Object -First 1
        if ($m) { return $m.Matches[0].Groups[1].Value.Trim() }
    }
    return $default
}

# ---------- Minecraft status ping (same method as updater.ps1) ----------
function ConvertTo-VarInt([int]$value) {
    $bytes = New-Object System.Collections.Generic.List[byte]
    while ($true) {
        if (($value -band -128) -eq 0) { $bytes.Add([byte]$value); break }
        $bytes.Add([byte](($value -band 127) -bor 128))
        $value = $value -shr 7
    }
    return ,$bytes.ToArray()
}

function Read-Exact($stream, [int]$count) {
    $buf = New-Object byte[] $count
    $off = 0
    while ($off -lt $count) {
        $n = $stream.Read($buf, $off, $count - $off)
        if ($n -le 0) { throw "connection closed" }
        $off += $n
    }
    return ,$buf
}

function Read-VarInt($stream) {
    $result = 0
    $shift = 0
    while ($true) {
        $b = $stream.ReadByte()
        if ($b -lt 0) { throw "connection closed" }
        $result = $result -bor (($b -band 127) -shl $shift)
        if (($b -band 128) -eq 0) { break }
        $shift += 7
        if ($shift -gt 35) { throw "bad varint" }
    }
    return $result
}

# Returns the number of players online, or -1 if the server did not answer (stopped or starting).
function Get-OnlinePlayers([int]$port) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        $iar = $client.BeginConnect("127.0.0.1", $port, $null, $null)
        if (-not $iar.AsyncWaitHandle.WaitOne(3000, $false)) { return -1 }
        $client.EndConnect($iar)
        $client.ReceiveTimeout = 5000
        $client.SendTimeout = 5000
        $stream = $client.GetStream()

        $hostBytes = [System.Text.Encoding]::UTF8.GetBytes("localhost")
        $data = New-Object System.Collections.Generic.List[byte]
        $data.Add(0)
        $data.AddRange([byte[]](ConvertTo-VarInt 767))
        $data.AddRange([byte[]](ConvertTo-VarInt $hostBytes.Length))
        $data.AddRange($hostBytes)
        $data.Add([byte](($port -shr 8) -band 255))
        $data.Add([byte]($port -band 255))
        $data.Add(1)
        $packet = New-Object System.Collections.Generic.List[byte]
        $packet.AddRange([byte[]](ConvertTo-VarInt $data.Count))
        $packet.AddRange($data)
        $packet.Add(1)
        $packet.Add(0)
        $out = $packet.ToArray()
        $stream.Write($out, 0, $out.Length)

        $len = Read-VarInt $stream
        $payload = Read-Exact $stream $len
        $ms = New-Object System.IO.MemoryStream(,$payload)
        $null = Read-VarInt $ms
        $strLen = Read-VarInt $ms
        $strBytes = Read-Exact $ms $strLen
        $json = [System.Text.Encoding]::UTF8.GetString($strBytes) | ConvertFrom-Json
        return [int]$json.players.online
    } catch {
        return -1
    } finally {
        $client.Close()
    }
}

# ---------- Crafty (same method as watch-server.ps1) ----------
function Send-ServerCommand([string]$cmd) {
    if ($DryRun) { Log "would send server command: $cmd"; return $true }
    if (-not $CraftyToken) { Log "no Crafty key set in settings.local.ps1, command skipped: $cmd"; return $false }
    $serverId = Split-Path $ServerDir -Leaf
    $call = @{
        Uri = ($CraftyUrl.TrimEnd("/") + "/api/v2/servers/" + $serverId + "/stdin")
        Method = "Post"; Body = $cmd; ContentType = "text/plain"
        Headers = @{ Authorization = ("Bearer " + $CraftyToken) }
    }
    try {
        if ($PSVersionTable.PSVersion.Major -ge 6) {
            $call["SkipCertificateCheck"] = $true
        } elseif (-not ("TrustLocalCert" -as [type])) {
            # Crafty uses a self signed certificate. Windows PowerShell needs this to talk to it on this PC.
            Add-Type -TypeDefinition "using System.Net; using System.Security.Cryptography.X509Certificates; public class TrustLocalCert : ICertificatePolicy { public bool CheckValidationResult(ServicePoint sp, X509Certificate c, WebRequest r, int p) { return true; } }"
            [System.Net.ServicePointManager]::CertificatePolicy = New-Object TrustLocalCert
        }
        Invoke-RestMethod @call | Out-Null
        return $true
    } catch {
        Log "server command failed ($cmd): $($_.Exception.Message)"
        return $false
    }
}

# After a command, quote Chunksmith's answer from the server log so the guard log shows what happened.
function Get-ChunksmithReply {
    Start-Sleep -Seconds 3
    try {
        $hit = Get-Content -Path $ServerLog -Tail 300 |
            Select-String -Pattern 'Task paused|Task continuing|No tasks to (pause|continue)|Task finished|Task stopped' |
            Select-Object -Last 1
        if ($hit) { return ($hit.Line -replace '^.*?\]: ', '') }
    } catch { }
    return "(no reply found in the server log)"
}

# ---------- main loop ----------
$gamePort = $GamePort
if (-not $gamePort) { $gamePort = [int](Get-Prop (Join-Path $ServerDir "server.properties") "server-port" "25565") }

$lastSent = ""          # "pause" or "continue": what this guard last told Chunksmith
$emptySince = $null     # when the server was first seen empty in the current empty spell
$wasOff = $false
$lastSeen = -2

Log "pregen guard started (check every $GuardPollSeconds s, continue after $GuardEmptyMinutes min empty, game port $gamePort)"

while ($true) {
    if (Test-Path $OffFlag) {
        if (-not $wasOff) { Log "pregen-guard.off is present: guard paused, sending nothing"; $wasOff = $true }
    } else {
        if ($wasOff) { Log "pregen-guard.off removed: guard active again"; $wasOff = $false; $lastSent = ""; $emptySince = $null }

        $players = Get-OnlinePlayers $gamePort
        if ($players -ne $lastSeen) {
            if ($players -lt 0) { Log "server not answering (stopped or starting): waiting" }
            else { Log "players online: $players" }
            $lastSeen = $players
        }

        if ($players -lt 0) {
            # Server down or starting. After a restart the run stays paused (continueOnRestart is false),
            # so forget what was sent and decide fresh once it answers again.
            $lastSent = ""
            $emptySince = $null
        } elseif ($players -gt 0) {
            $emptySince = $null
            if ($lastSent -ne "pause") {
                if (Send-ServerCommand "cs pause") {
                    $lastSent = "pause"
                    if (-not $DryRun) { Log ("sent cs pause. Chunksmith: " + (Get-ChunksmithReply)) }
                }
            }
        } else {
            if (-not $emptySince) { $emptySince = Get-Date }
            $emptyMin = ((Get-Date) - $emptySince).TotalMinutes
            if ($lastSent -ne "continue" -and $emptyMin -ge $GuardEmptyMinutes) {
                if (Send-ServerCommand "cs continue") {
                    $lastSent = "continue"
                    if (-not $DryRun) { Log ("sent cs continue. Chunksmith: " + (Get-ChunksmithReply)) }
                }
            } elseif ($Once -and $lastSent -ne "continue") {
                Log ("empty for {0:N1} of {1} minutes: would send cs continue once it reaches {1}" -f $emptyMin, $GuardEmptyMinutes)
            }
        }
    }
    if ($Once) { break }
    Start-Sleep -Seconds $GuardPollSeconds
}
