param(
    [Parameter(Mandatory)][string]$PaperJar,
    [switch]$AcceptMinecraftEula
)
$ErrorActionPreference = 'Stop'
if (!$AcceptMinecraftEula) { throw 'Accept the Minecraft EULA before running Paper.' }
$paper = (Resolve-Path -LiteralPath $PaperJar).Path
$repo = Split-Path $PSScriptRoot
$plugin = Join-Path $repo 'server-paper/build/libs/serverlayer-paper-26.2-0.3.13.jar'
if (!(Test-Path -LiteralPath $plugin)) { throw 'Run gradlew build first.' }
$server = Join-Path $repo '.local/paper-test'
New-Item -Path (Join-Path $server 'plugins') -ItemType Directory -Force | Out-Null
Copy-Item -LiteralPath $plugin -Destination (Join-Path $server 'plugins')
'eula=true' | Set-Content -LiteralPath (Join-Path $server 'eula.txt') -Encoding utf8
@"
server-ip=127.0.0.1
server-port=25588
online-mode=true
network-compression-threshold=-1
motd=ServerLayer local test
view-distance=4
simulation-distance=3
"@ | Set-Content -LiteralPath (Join-Path $server 'server.properties') -Encoding utf8
$spigot = Join-Path $server 'spigot.yml'
if (!(Test-Path -LiteralPath $spigot)) {
    'messages:' | Set-Content -LiteralPath $spigot -Encoding utf8
}
$settings = Get-Content -LiteralPath $spigot -Raw -Encoding utf8
$reason = 'ServerLayer\n\nWrong Minecraft version.\n\nRequired: Minecraft {0} + ServerLayer 0.3.13\n\nSelect the matching profile and reconnect.'
foreach ($key in 'outdated-client', 'outdated-server') {
    $line = "  ${key}: `"$reason`""
    $matcher = "(?m)^  ${key}:[^\r\n]*(?:\r?\n(?:[ \t]{4,}[^\r\n]*|[ \t]*(?=\r?$)))*"
    if ($settings -match $matcher) {
        $settings = [regex]::Replace($settings, $matcher, [System.Text.RegularExpressions.MatchEvaluator]{ param($match) $line })
    } else {
        $settings = $settings.Replace('messages:', "messages:`n$line")
    }
}
Set-Content -LiteralPath $spigot -Value $settings -Encoding utf8
$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { 'java' }
Push-Location $server
try { & $java -Xmx2G -XX:ActiveProcessorCount=4 -jar $paper nogui }
finally { Pop-Location }
