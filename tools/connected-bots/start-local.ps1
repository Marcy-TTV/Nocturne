$ErrorActionPreference = 'Stop'
$project = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$directory = Join-Path $project 'serveur-nocturne-local'
$paper = Join-Path $project 'serveur-test/paper.jar'
$plugin = Join-Path $project 'build/libs/Nocturne-1.0.0-dev.jar'
$tools = Join-Path $project '.tools'
$javaCandidates = @(
    if (Test-Path -LiteralPath $tools -PathType Container) {
        Get-ChildItem -LiteralPath $tools -Directory -Filter 'jdk*' | ForEach-Object {
            Join-Path $_.FullName 'bin/java.exe'
        }
    }
    if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' }
    Get-Command java.exe -CommandType Application -All -ErrorAction SilentlyContinue | ForEach-Object { $_.Source }
    $jetBrainsRoots = @(
        (Join-Path $env:LOCALAPPDATA 'Programs')
        (Join-Path $env:ProgramFiles 'JetBrains')
    )
    foreach ($root in $jetBrainsRoots) {
        Get-ChildItem -LiteralPath $root -Directory -ErrorAction SilentlyContinue | ForEach-Object {
            Join-Path $_.FullName 'jbr/bin/java.exe'
        }
    }
)
$java = foreach ($candidate in ($javaCandidates | Select-Object -Unique)) {
    if (!(Test-Path -LiteralPath $candidate -PathType Leaf)) { continue }
    try { $version = @(& $candidate --version 2>$null)[0] }
    catch { continue }
    if ($LASTEXITCODE -eq 0 -and $version -match '^(openjdk|java)\s+25([.\s+-]|$)') {
        $candidate
        break
    }
}
if (!$java) { throw 'Java 25 est introuvable. Renseignez JAVA_HOME ou placez un JDK 25 dans .tools.' }
if (!(Test-Path $paper) -or !(Test-Path $plugin)) { throw 'Le JAR Paper ou Nocturne est introuvable. Lancez compiler.bat si necessaire.' }

New-Item -ItemType Directory -Force $directory | Out-Null
$lock = [IO.File]::Open((Join-Path $directory 'launcher.lock'), 'OpenOrCreate', 'Write', 'None')
try {
    $properties = Join-Path $directory 'server.properties'
    $template = Join-Path $PSScriptRoot 'server.local.properties'
    if (!(Test-Path $properties)) { Copy-Item $template $properties }
    $required = @{
        'server-ip' = '127.0.0.1'
        'server-port' = '25576'
        'online-mode' = 'false'
        'enforce-secure-profile' = 'false'
        'enable-query' = 'false'
        'enable-rcon' = 'false'
        'enable-jmx-monitoring' = 'false'
        'management-server-enabled' = 'false'
    }
    $settings = Get-Content -LiteralPath $properties
    foreach ($key in $required.Keys) {
        $matchesForKey = @($settings | Where-Object { $_ -match ('^\s*' + [regex]::Escape($key) + '\s*[:=]') })
        if ($matchesForKey.Count -ne 1 -or $matchesForKey[0] -cne "$key=$($required[$key])") {
            throw "Le serveur local exige $key=$($required[$key]). Corrigez uniquement serveur-nocturne-local/server.properties."
        }
    }
    $maxPlayers = @($settings | Where-Object { $_ -match '^\s*max-players\s*[:=]\s*(\d+)\s*$' })
    if ($maxPlayers.Count -ne 1 -or [int]($maxPlayers[0] -replace '^\s*max-players\s*[:=]\s*', '').Trim() -lt 30) {
        $updated = @($settings | Where-Object { $_ -notmatch '^\s*max-players\s*[:=]' }) + 'max-players=30'
        [IO.File]::WriteAllLines($properties, $updated, [Text.UTF8Encoding]::new($false))
    }
    $eula = Join-Path $directory 'eula.txt'
    if (!(Test-Path $eula)) {
        Write-Host 'Conditions Minecraft : https://aka.ms/MinecraftEULA'
        if ((Read-Host "Tapez O si vous acceptez les conditions pour ce serveur de test") -ine 'O') { return }
        'eula=true' | Set-Content -LiteralPath $eula -Encoding Ascii
    }
    $plugins = New-Item -ItemType Directory -Force (Join-Path $directory 'plugins')
    Copy-Item $paper (Join-Path $directory 'paper.jar') -Force
    Copy-Item $plugin (Join-Path $plugins.FullName 'Nocturne-1.0.0-dev.jar') -Force
    $vanilla = Join-Path $project 'serveur-test/cache/mojang_26.3.jar'
    $localCache = Join-Path $directory 'cache'
    if ((Test-Path $vanilla) -and !(Test-Path (Join-Path $localCache 'mojang_26.3.jar'))) {
        New-Item -ItemType Directory -Force $localCache | Out-Null
        Copy-Item $vanilla $localCache
    }
    Write-Host 'Minecraft Java 26.3 : 127.0.0.1:25576'
    Write-Host 'Console : op VOTRE_PSEUDO. En jeu : /nocturne admin ou /nocturne test avec les bots.'
    Write-Host 'Pour arreter le serveur proprement, tapez stop dans cette console.'
    Push-Location $directory
    try {
        & $java '-Dnocturne.localOfflineBots=true' -Xms1G -Xmx3G -jar paper.jar --host 127.0.0.1 --port 25576 --nogui
        exit $LASTEXITCODE
    } finally { Pop-Location }
} finally { $lock.Dispose() }
