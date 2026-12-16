# SayBlock installer for Windows (official Minecraft Launcher).
# Adds Fabric for Minecraft 26.4, puts SayBlock + Fabric API in their own game folder (%APPDATA%\.minecraft\sayblock),
# and creates a "SayBlock" profile in the launcher. Your normal Minecraft and other mods are not touched.

$ErrorActionPreference = 'Stop'
Remove-TypeData System.Array -ErrorAction SilentlyContinue   # Windows PowerShell 5.1 JSON array bug
$ProgressPreference = 'SilentlyContinue'   # makes downloads much faster in Windows PowerShell
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$mcVersion = '26.4'
$loader = '0.20.1'
$icon = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAIAAAACACAYAAADDPmHLAAAFAUlEQVR4Xu3cIc5lRRAG0NkIggQUEoJCkuBmAWMR41gAW8AjWAFLYHdgOyeV16lQ73Lp+73kGKa6b1fVp37Bhy+++vbveK4P/od4lgTg4RKAh0sAHi4BeLgE4OESgIfbBuD0n/1e7dePX79k/bQEoOj5Si5c1k9LAIqer+TCZf20BKDo+UouXNZPSwCKnq/kwmX9tASg6PlKLlzWT0sAip6v5MJl/bQEoOj5Si5c1k9LAIqe78RAyPquBKDo+U5cuKzvSgCKnu/Ehcv6rgSg6PlOXLis7xoPgOflz3+XP/9d3Z/n78aFy/quBKC4405cuKzvSgCKO+7Ehcv6rgSguONOXLis70oAijsmuTBZf7UEoLhjkguX9VdLAIo7JrlwWX+1BKC4Y5ILl/VXGw/A/+1nv9NcuKy/WgJQ9DzJhcv6qyUARc+TXLisv1oCUPQ8yYXL+qslAEXPT5IAFD0/SQJQ9PwkCUDR85MkAEXPT5IAFD0/SQJQ9PwkCUDR85NsA7Cz+33847uXPv/100uf/vzhJe+bZr+nSQA27Pc0CcCG/Z4mAdiw39MkABv2e5oEYMN+T5MAbNjvaRKADfs9zb8OwI4DlQuXC7+a/ZwmAdiwn9MkABv2c5oEYMN+TpMAbNjPaRKADfs5TQKwYT+nSQA27Oc0bw/Ab5++eclAdP3y45cv/f7z9y95n+znNAlAcefKfk6TABR3ruznNAlAcefKfk6TABR3ruznNAlAcefKfk6TABR3ruznNAlAcefKfk7z9gA48C7/hwqyXtbLetnPaRKA4szKfk6TABRnVvZzmgSgOLOyn9MkAMWZlf2cJgEozqzs5zQJQHFmZT+nSQCKMyv7Oc3bA+DA5cDlH3ZkvfzDk6yX/ZwmASjOrOznNAlAcWZlP6dJAIozK/s5TQJQnFnZz2kSgOLMyn5OkwAUZ1b2c5oEoDizsp/T/OcBcKFdLkwuXN4n39vle7qc57QEoLhz5Xu7fE+X85yWABR3rnxvl+/pcp7TEoDizpXv7fI9Xc5zWgJQ3LnyvV2+p8t5TksAijtXvrfL93Q5z2kJQHHnyvd2+Z4u5zktASjuXPneLt/T5TynvT0ADlwOXA5E3ifrZb1cqHzvNOc5LQEozqxcuHzvNOc5LQEozqxcuHzvNOc5LQEozqxcuHzvNOc5LQEozqxcuHzvNOc5LQEozqxcuHzvNOc5LQEozqxcuHzvNOc5LQEozqxcuHzvNOc57e0BcGCyYVnf5X1dBkIGqsvvyXlOSwA2XLhcaJffk/OclgBsuHC50C6/J+c5LQHYcOFyoV1+T85zWgKw4cLlQrv8npzntARgw4XLhXb5PTnPaQnAhguXC+3ye3Ke0xKADRcuF9rl9+Q8p709AA5MDqTLgcl6+R55n6zv8j45z2kJQPGmzoKs7/I+Oc9pCUDxps6CrO/yPjnPaQlA8abOgqzv8j45z2kJQPGmzoKs7/I+Oc9pCUDxps6CrO/yPjnPaQlA8abOgqzv8j45z2kJQPGmzoKs7/I+Oc9pbw+AA5d/uJEDkfXT/J6s7zIQcp7TEoANvyfru1y4nOe0BGDD78n6Lhcu5zktAdjwe7K+y4XLeU5LADb8nqzvcuFyntMSgA2/J+u7XLic57QEYMPvyfouFy7nOS0B2PB7sr7Lhct5Tnt7AOLeEoCHSwAeLgF4uATg4RKAh0sAHi4BeLh/AIDGPZjwP63qAAAAAElFTkSuQmCC'

function Step($t) { Write-Host ''; Write-Host "== $t" -ForegroundColor Cyan }

Write-Host 'SayBlock installer  (Minecraft 26.4 + Fabric)' -ForegroundColor Green

$mc = Join-Path $env:APPDATA '.minecraft'
if (-not (Test-Path $mc)) { throw "Couldn't find $mc. Open the Minecraft Launcher and start the game once, then run this again." }

while (Get-Process -Name 'MinecraftLauncher' -ErrorAction SilentlyContinue) {
	Write-Host 'The Minecraft Launcher is open. Close it (it would undo the new profile), then press Enter.' -ForegroundColor Yellow
	Read-Host | Out-Null
}

Step 'Installing Fabric'
try {
	$latest = (Invoke-RestMethod "https://meta.fabricmc.net/v2/versions/loader/$mcVersion" -UseBasicParsing)[0].loader.version
	if ($latest) { $loader = $latest }
} catch { }
$id = "fabric-loader-$loader-$mcVersion"
$vdir = Join-Path $mc "versions\$id"
New-Item -ItemType Directory -Force $vdir | Out-Null
Invoke-WebRequest "https://meta.fabricmc.net/v2/versions/loader/$mcVersion/$loader/profile/json" -OutFile (Join-Path $vdir "$id.json") -UseBasicParsing
$jar = Join-Path $vdir "$id.jar"
if (-not (Test-Path $jar)) { New-Item -ItemType File $jar | Out-Null }
Write-Host "Fabric $loader ready."

Step 'Copying the mods'
$game = Join-Path $mc 'sayblock'
$mods = Join-Path $game 'mods'
New-Item -ItemType Directory -Force $mods | Out-Null
Get-ChildItem $mods -Filter 'sayblock-*.jar' | Remove-Item -Force
Get-ChildItem $mods -Filter 'fabric-api-*.jar' | Remove-Item -Force
Copy-Item (Join-Path $here 'mods\*.jar') $mods -Force
# bring over your settings and server list the first time
foreach ($f in 'options.txt', 'servers.dat') {
	$src = Join-Path $mc $f; $dst = Join-Path $game $f
	if ((Test-Path $src) -and -not (Test-Path $dst)) { Copy-Item $src $dst }
}
Write-Host "Mods are in $mods"

Step 'Adding the SayBlock profile to the launcher'
$done = $false
foreach ($name in 'launcher_profiles.json', 'launcher_profiles_microsoft_store.json') {
	$p = Join-Path $mc $name
	if (-not (Test-Path $p)) { continue }
	Copy-Item $p "$p.sayblock-backup" -Force
	$json = [IO.File]::ReadAllText($p) | ConvertFrom-Json
	if (-not $json.profiles) { $json | Add-Member -NotePropertyName profiles -NotePropertyValue ([pscustomobject]@{}) -Force }
	$now = (Get-Date).ToUniversalTime().ToString('yyyy-MM-ddTHH:mm:ss.fffZ')
	$prof = [pscustomobject]@{
		name = 'SayBlock'; type = 'custom'; created = $now; lastUsed = $now
		icon = $icon; lastVersionId = $id; gameDir = $game
	}
	$json.profiles | Add-Member -NotePropertyName 'sayblock' -NotePropertyValue $prof -Force
	[IO.File]::WriteAllText($p, ($json | ConvertTo-Json -Depth 100), (New-Object Text.UTF8Encoding $false))
	$done = $true
}
if (-not $done) { throw "No launcher_profiles.json in $mc. Open the Minecraft Launcher once, close it, and run this again." }
Write-Host 'Profile "SayBlock" added.'

Step 'Speech model'
$models = Join-Path $game 'sayblock\models'
New-Item -ItemType Directory -Force $models | Out-Null
$model = Join-Path $models 'ggml-base.en.bin'
if (Test-Path $model) {
	Write-Host 'Already downloaded.'
} else {
	$ans = Read-Host 'Download the speech model now? 142 MB, one time only [Y/n]'
	if ($ans -notmatch '^[nN]') {
		Write-Host 'Downloading (this can take a minute)...'
		Invoke-WebRequest 'https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.en.bin' -OutFile "$model.part" -UseBasicParsing
		Move-Item "$model.part" $model -Force
		Write-Host 'Done.'
	} else {
		Write-Host 'Skipped. You can download it in game: press K, then Download.'
	}
}

Step 'Checking the Visual C++ runtime (needed by the speech engine)'
$sys = Join-Path $env:WINDIR 'System32'
$missing = @('msvcp140.dll', 'vcruntime140.dll', 'vcruntime140_1.dll', 'vcomp140.dll') | Where-Object { -not (Test-Path (Join-Path $sys $_)) }
if ($missing) {
	Write-Host ('Missing: ' + ($missing -join ', ')) -ForegroundColor Yellow
	$ans = Read-Host 'Download and run the Microsoft Visual C++ Redistributable installer now? [Y/n]'
	if ($ans -notmatch '^[nN]') {
		$vc = Join-Path $env:TEMP 'vc_redist.x64.exe'
		Invoke-WebRequest 'https://aka.ms/vs/17/release/vc_redist.x64.exe' -OutFile $vc -UseBasicParsing
		Start-Process $vc -ArgumentList '/install', '/passive', '/norestart' -Wait
	}
} else {
	Write-Host 'OK.'
}

Write-Host ''
Write-Host 'All set!' -ForegroundColor Green
Write-Host ' 1. Open the Minecraft Launcher, pick the "SayBlock" profile (next to the Play button), press Play.'
Write-Host ' 2. Join the server. The owner must /op you, or nothing gets cleared.'
Write-Host ' 3. Press K in game for the SayBlock menu (mic, sensitivity, radius).'
