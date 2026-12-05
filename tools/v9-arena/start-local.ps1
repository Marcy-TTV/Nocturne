param(
    [string]$Runtime = (Join-Path $env:LOCALAPPDATA 'Nocturne-V9-Paper'),
    [string]$ArenaSave = (Join-Path $env:APPDATA '.minecraft/saves/Nocturne-V9-Epic-Village-Arene'),
    [string]$PaperSource = (Join-Path $env:USERPROFILE 'OneDrive/Bureau/Nocturne-main/serveur-nocturne-local'),
    [ValidateRange(1024, 65535)][int]$Port = 25592,
    [string]$PluginArtifact,
    [string]$ServerMotd = 'Nocturne V9 - Epic Medieval Village',
    [switch]$TestWithBots,
    [switch]$PrepareOnly
)

$ErrorActionPreference = 'Stop'
$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$artifact = if ($PluginArtifact) { $PluginArtifact } else { Join-Path $repoRoot 'build/libs/Nocturne-1.0.0-dev.jar' }
if ($TestWithBots) {
    if (!$PSBoundParameters.ContainsKey('Runtime')) { $Runtime = Join-Path $env:LOCALAPPDATA 'Nocturne-V9-Test' }
    if (!$PSBoundParameters.ContainsKey('Port')) { $Port = 25596 }
}
$onlineMode = if ($TestWithBots) { 'false' } else { 'true' }
$runtimePath = [IO.Path]::GetFullPath($Runtime)
$properties = Join-Path $runtimePath 'server.properties'
$pluginDirectory = Join-Path $runtimePath 'plugins/Nocturne'
$levelName = 'world'
$arenaName = 'nocturne_epic_village'

function Write-NewFile([string]$Path, [string[]]$Lines) {
    if (!(Test-Path -LiteralPath $Path)) {
        [IO.File]::WriteAllLines($Path, $Lines, [Text.UTF8Encoding]::new($false))
    }
}

if (!(Test-Path -LiteralPath $artifact -PathType Leaf)) {
    throw 'JAR Nocturne absent dans build/libs. Compilez la V9 avec gradlew.bat build.'
}
$null = New-Item -ItemType Directory -Force $runtimePath
$launcherLock = [IO.File]::Open((Join-Path $runtimePath 'nocturne-v9-launcher.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
try {
    $paperJar = Join-Path $runtimePath 'paper.jar'
    if (!(Test-Path -LiteralPath $paperJar -PathType Leaf)) {
        $sourceJar = Join-Path $PaperSource 'paper.jar'
        if (!(Test-Path -LiteralPath $sourceJar -PathType Leaf)) {
            throw 'Paper 26.3 absent. Indiquez le dossier de votre installation Paper avec -PaperSource.'
        }
        foreach ($directory in 'libraries', 'versions', 'cache', '.paper') {
            $source = Join-Path $PaperSource $directory
            if ((Test-Path -LiteralPath $source -PathType Container) -and !(Test-Path -LiteralPath (Join-Path $runtimePath $directory))) {
                Copy-Item -LiteralPath $source -Destination $runtimePath -Recurse
            }
        }
        Copy-Item -LiteralPath $sourceJar -Destination $paperJar
    }

    Write-NewFile $properties @('server-ip=127.0.0.1', "server-port=$Port", "online-mode=$onlineMode",
        "enforce-secure-profile=$onlineMode",
        'max-players=30', 'white-list=false', 'enable-rcon=false', 'enable-query=false', 'spawn-protection=0',
        'difficulty=peaceful', "motd=$ServerMotd", "level-name=$levelName",
        'level-type=minecraft:flat', 'generator-settings={"biome":"minecraft:plains","layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:grass_block","height":1}]}',
        'view-distance=8', 'simulation-distance=5')
    $serverSettings = Get-Content -LiteralPath $properties -Raw | ConvertFrom-StringData
    if ($serverSettings['level-name'] -cne $levelName -or $serverSettings['server-ip'] -ne '127.0.0.1') {
        throw 'Choisissez un dossier V9 dedie avec level-name=world et server-ip=127.0.0.1.'
    }
    if ($serverSettings['online-mode'] -ne $onlineMode) {
        throw 'Le test avec bots utilise une instance separee du serveur V9 authentifie.'
    }

    $dimensions = Join-Path $runtimePath "$levelName/dimensions/minecraft"
    $destination = Join-Path $dimensions $arenaName
    if (!(Test-Path -LiteralPath $destination)) {
        $source = Join-Path $ArenaSave 'dimensions/minecraft/overworld'
        if (!(Test-Path -LiteralPath (Join-Path $source 'region/r.0.-3.mca') -PathType Leaf) -or
            !(Test-Path -LiteralPath (Join-Path $ArenaSave 'CREDITS.txt') -PathType Leaf)) {
            throw 'Sauvegarde approuvee absente ou incomplete. Indiquez son dossier avec -ArenaSave.'
        }
        $null = New-Item -ItemType Directory -Force $dimensions
        $stage = Join-Path $runtimePath ('.arena-import-' + [Guid]::NewGuid().ToString('N'))
        $null = New-Item -ItemType Directory $stage
        foreach ($directory in 'region', 'entities', 'poi', 'data') {
            $sourcePart = Join-Path $source $directory
            if (Test-Path -LiteralPath $sourcePart -PathType Container) {
                Copy-Item -LiteralPath $sourcePart -Destination $stage -Recurse
            }
        }
        Copy-Item -LiteralPath (Join-Path $ArenaSave 'CREDITS.txt') -Destination $stage
        [IO.Directory]::Move($stage, $destination)
    }

    $null = New-Item -ItemType Directory -Force $pluginDirectory
    Write-NewFile (Join-Path $pluginDirectory 'arenas.yml') @("world: $arenaName", 'generated: false', 'spawns: []')
    if (!(Test-Path -LiteralPath (Join-Path $pluginDirectory 'config.yml'))) {
        $defaults = Get-Content -LiteralPath (Join-Path $repoRoot 'src/main/resources/config.yml') -Encoding UTF8
        Write-NewFile (Join-Path $pluginDirectory 'config.yml') ($defaults -replace '^debate-roaming: false$', 'debate-roaming: true')
    }
    Copy-Item -LiteralPath $artifact -Destination (Join-Path $runtimePath 'plugins/Nocturne-1.0.0-dev.jar') -Force

    $eula = Join-Path $runtimePath 'eula.txt'
    if (!(Test-Path -LiteralPath $eula)) {
        $localEula = Join-Path $PaperSource 'eula.txt'
        if ((Test-Path -LiteralPath $localEula -PathType Leaf) -and (Select-String -LiteralPath $localEula -Pattern '^eula=true\s*$' -Quiet)) {
            Copy-Item -LiteralPath $localEula -Destination $eula
        }
    }
    if ($PrepareOnly) { Write-Host "Instance V9 preparee dans $runtimePath"; return }
    if (!(Test-Path -LiteralPath $eula) -or !(Select-String -LiteralPath $eula -Pattern '^eula=true\s*$' -Quiet)) {
        Write-Host 'Conditions Minecraft : https://aka.ms/MinecraftEULA'
        if ((Read-Host 'Acceptez-vous les conditions Minecraft ? [O/N]') -ne 'O') { return }
        [IO.File]::WriteAllLines($eula, @('eula=true'))
    }

    $java = Join-Path $env:LOCALAPPDATA 'Programs/IntelliJ IDEA/jbr/bin/java.exe'
    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME 'bin/java.exe'
        if (Test-Path -LiteralPath $candidate -PathType Leaf) { $java = $candidate }
    }
    if (!(Test-Path -LiteralPath $java -PathType Leaf)) { $java = (Get-Command java.exe).Source }
    $javaOptions = @('-Xms512M', '-Xmx3G', '-Dterminal.jline=false', '-Dnocturne.loopbackPack=true')
    $worker = $null
    if ($TestWithBots) {
        $botDirectory = Join-Path $repoRoot 'tools/connected-bots'
        if (!(Test-Path -LiteralPath (Join-Path $botDirectory 'node_modules/minecraft-data/data/dataPaths.json'))) {
            throw 'Dependances des bots absentes dans tools/connected-bots/node_modules.'
        }
        $node = (Get-Command node.exe).Source
        $botScript = Join-Path $botDirectory 'nocturne-bots.cjs'
        $botConfig = Join-Path $runtimePath 'bots.local.json'
        $accounts = @(1..24 | ForEach-Object { "BOT$_" })
        $json = @{minecraftPort=[int]$serverSettings['server-port']; accounts=$accounts;
            bridgeFile='plugins/Nocturne/connected-bots-bridge.json'} | ConvertTo-Json
        [IO.File]::WriteAllText($botConfig, $json, [Text.UTF8Encoding]::new($false))
        $worker = Start-Process -FilePath $node -ArgumentList @('"' + $botScript + '"', '--local', '"' + $botConfig + '"') `
            -WorkingDirectory $runtimePath -WindowStyle Hidden -PassThru `
            -RedirectStandardOutput (Join-Path $runtimePath 'bots.log') -RedirectStandardError (Join-Path $runtimePath 'bots-errors.log')
        $javaOptions += '-Dnocturne.localOfflineBots=true', '-Dnocturne.acceleratedTest=true'
        Write-Host 'Recette locale : op PSEUDO puis /nocturne test. Les bots attendent votre lancement.'
    }
    Write-Host "Minecraft Java 26.3 : 127.0.0.1:$($serverSettings['server-port'])"
    Write-Host 'Administration : op PSEUDO dans cette console, puis /nocturne admin dans Minecraft.'
    Write-Host 'Arret propre : stop dans cette console.'
    Push-Location $runtimePath
    try {
        & $java @javaOptions -jar $paperJar --nogui
        exit $LASTEXITCODE
    } finally {
        Pop-Location
        if ($worker -and !$worker.HasExited) { Stop-Process -InputObject $worker -ErrorAction SilentlyContinue }
    }
} finally {
    $launcherLock.Dispose()
}
