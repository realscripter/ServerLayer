param(
    [Parameter(Mandatory)][string]$VelocityJar,
    [Parameter(Mandatory)][string]$PaperJar,
    [Parameter(Mandatory)][string]$NetworkModJar,
    [Parameter(Mandatory)][string]$ServerLayerVelocityJar,
    [switch]$AcceptMinecraftEula
)
$ErrorActionPreference = 'Stop'
if (!$AcceptMinecraftEula) { throw 'Accept the Minecraft EULA before creating the Paper test servers.' }

$velocity = (Resolve-Path -LiteralPath $VelocityJar).Path
$paper = (Resolve-Path -LiteralPath $PaperJar).Path
$package = (Resolve-Path -LiteralPath $NetworkModJar).Path
$plugin = (Resolve-Path -LiteralPath $ServerLayerVelocityJar).Path
$root = Join-Path (Split-Path $PSScriptRoot) ('.local/velocity-lifecycle-' + [guid]::NewGuid().ToString('N'))
$proxy = Join-Path $root 'proxy'
New-Item -ItemType Directory -Force "$proxy/plugins/serverlayer" | Out-Null
Copy-Item -LiteralPath $velocity -Destination "$proxy/velocity.jar"
Copy-Item -LiteralPath $plugin -Destination "$proxy/plugins/serverlayer.jar"
Copy-Item -LiteralPath $package -Destination "$proxy/plugins/serverlayer/network-mod.jar"

$jar = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/jar.exe' } else { 'jar' }
Push-Location $proxy
try {
    & $jar xf velocity.jar default-velocity.toml
    if ($LASTEXITCODE) { throw 'Could not extract Velocity defaults.' }
    $config = Get-Content -Raw -Encoding utf8 -LiteralPath default-velocity.toml
    $config = [regex]::Replace($config, '(?m)^bind\s*=.*$', 'bind = "127.0.0.1:25591"')
    $config = [regex]::Replace($config, '(?m)^player-info-forwarding-mode\s*=.*$', 'player-info-forwarding-mode = "NONE"')
    $config = [regex]::Replace($config, '(?ms)^\[servers\]\s*.*?(?=^\[)', @"
[servers]
alpha = "127.0.0.1:25592"
beta = "127.0.0.1:25593"
try = ["alpha"]

"@ + [Environment]::NewLine)
    $config = [regex]::Replace($config, '(?ms)^\[forced-hosts\]\s*.*?(?=^\[)', "[forced-hosts]`n`n")
    if (!$config.Contains('127.0.0.1:25591') -or !$config.Contains('try = ["alpha"]')) {
        throw 'Velocity defaults did not match the test configuration.'
    }
    Set-Content -LiteralPath velocity.toml -Value $config -Encoding utf8NoBOM
} finally {
    Pop-Location
}

foreach ($backend in @(@('alpha', 25592), @('beta', 25593))) {
    $directory = Join-Path $root $backend[0]
    New-Item -ItemType Directory $directory | Out-Null
    Copy-Item -LiteralPath $paper -Destination "$directory/paper.jar"
    'eula=true' | Set-Content -LiteralPath "$directory/eula.txt" -Encoding utf8NoBOM
    @"
server-ip=127.0.0.1
server-port=$($backend[1])
online-mode=false
white-list=false
motd=ServerLayer test $($backend[0])
view-distance=4
simulation-distance=3
level-type=minecraft:flat
generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"structure_overrides":[]}
generate-structures=false
"@ | Set-Content -LiteralPath "$directory/server.properties" -Encoding utf8NoBOM
}

[pscustomobject]@{ Root = $root; Proxy = $proxy; Alpha = (Join-Path $root 'alpha'); Beta = (Join-Path $root 'beta') }
