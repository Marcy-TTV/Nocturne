[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][string]$Source,
    [Parameter(Mandatory = $true)][string]$Destination,
    [Parameter(Mandatory = $true)][string]$Jar
)

$ErrorActionPreference = 'Stop'
$utf8 = New-Object System.Text.UTF8Encoding($false)
$scriptRoot = [IO.Path]::GetFullPath($PSScriptRoot)
$sourcePath = [IO.Path]::GetFullPath($Source)
$destinationPath = [IO.Path]::GetFullPath($Destination)
$jarPath = [IO.Path]::GetFullPath($Jar)
$separator = [IO.Path]::DirectorySeparatorChar

function Require-File([string]$Path, [string]$Label) {
    if (-not [IO.File]::Exists($Path)) { throw "$Label introuvable : $Path" }
}

function Read-ServerProperties([string]$Path) {
    Require-File $Path 'server.properties'
    $bytes = [IO.File]::ReadAllBytes($Path)
    if ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF) {
        throw 'server.properties doit etre UTF-8 sans BOM.'
    }
    $encoding = New-Object System.Text.UTF8Encoding($false, $true)
    $text = $encoding.GetString($bytes)
    $values = [Collections.Generic.Dictionary[string,string]]::new([StringComparer]::Ordinal)
    foreach ($line in ($text -split '\r\n|\n|\r')) {
        $index = 0
        while ($index -lt $line.Length -and [int]$line[$index] -in @(9, 12, 32)) { $index++ }
        if ($index -eq $line.Length -or $line[$index] -in @('#', '!')) { continue }
        $slashCount = 0
        for ($tail = $line.Length - 1; $tail -ge 0 -and $line[$tail] -eq '\'; $tail--) { $slashCount++ }
        if (($slashCount % 2) -ne 0) { throw 'Continuation de ligne refusee dans server.properties.' }
        $start = $index
        while ($index -lt $line.Length -and [int]$line[$index] -notin @(9, 12, 32, 58, 61)) { $index++ }
        $key = $line.Substring($start, $index - $start)
        if (!$key -or $key.IndexOf('\') -ge 0) { throw 'Cle vide ou echappee refusee dans server.properties.' }
        while ($index -lt $line.Length -and [int]$line[$index] -in @(9, 12, 32)) { $index++ }
        if ($index -lt $line.Length -and $line[$index] -in @('=', ':')) { $index++ }
        while ($index -lt $line.Length -and [int]$line[$index] -in @(9, 12, 32)) { $index++ }
        $value = $line.Substring($index)
        if ($values.ContainsKey($key)) { throw "Cle dupliquee refusee dans server.properties : $key" }
        $values.Add($key, $value)
    }
    return ,$values
}

function Assert-PortAvailable([int]$Port) {
    $probe = New-Object Net.Sockets.TcpListener([Net.IPAddress]::Loopback, $Port)
    try {
        $probe.Server.ExclusiveAddressUse = $true
        $probe.Start()
    } catch [Net.Sockets.SocketException] {
        throw "Le port local $Port est deja utilise; arretez Paper avant la copie."
    } finally {
        if ($probe) { $probe.Stop() }
    }
}

function Assert-Java25([string]$Java, [string]$Label) {
    Require-File $Java $Label
    $psi = [Diagnostics.ProcessStartInfo]::new()
    $psi.FileName = $Java
    $psi.Arguments = '-version'
    $psi.UseShellExecute = $false
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $process = [Diagnostics.Process]::Start($psi)
    $stdout = $process.StandardOutput.ReadToEnd()
    $stderr = $process.StandardError.ReadToEnd()
    $process.WaitForExit()
    $versionText = [string]::Join([Environment]::NewLine, @($stdout, $stderr)).Trim()
    if ($process.ExitCode -ne 0 -or $versionText -notmatch '(?im)(?:version\s+"?25(?:[.+\-\s]|$)|openjdk\s+25(?:[.+\-\s]|$))') {
        throw "$Label doit etre Java 25. Version detectee : $versionText"
    }
    return $versionText
}

if (-not [IO.Directory]::Exists($sourcePath)) { throw "Source introuvable : $sourcePath" }
Require-File $jarPath 'JAR Nocturne 1.0.1'
if ([IO.Directory]::Exists($destinationPath) -or [IO.File]::Exists($destinationPath)) { throw "Destination existante : aucune copie par-dessus ($destinationPath)" }
$sourcePrefix = $sourcePath.TrimEnd($separator) + $separator
$destinationPrefix = $destinationPath.TrimEnd($separator) + $separator
if ($destinationPath.StartsWith($sourcePrefix, [StringComparison]::OrdinalIgnoreCase) -or $sourcePath.StartsWith($destinationPrefix, [StringComparison]::OrdinalIgnoreCase)) {
    throw 'La source et la destination ne doivent pas etre imbriquees.'
}

# Validate every launch-critical source condition before creating a destination.
$propertiesPath = Join-Path $sourcePath 'server.properties'
$sourceProperties = Read-ServerProperties $propertiesPath
if ($sourceProperties['server-ip'] -cne '127.0.0.1') { throw 'La source doit avoir server-ip=127.0.0.1.' }
if ($sourceProperties['online-mode'] -cne 'true') { throw 'La source doit avoir online-mode=true.' }
if ($sourceProperties['white-list'] -cne 'true') { throw 'La source doit avoir white-list=true.' }
if ($sourceProperties['server-port'] -notmatch '^[0-9]{1,5}$') { throw 'server-port absent ou invalide.' }
$port = [int]$sourceProperties['server-port']
if ($port -lt 1024 -or $port -gt 65535) { throw 'server-port doit etre compris entre 1024 et 65535.' }
if ($sourceProperties['max-players'] -notmatch '^[0-9]{1,2}$' -or [int]$sourceProperties['max-players'] -lt 1 -or [int]$sourceProperties['max-players'] -gt 24) {
    throw 'max-players doit etre compris entre 1 et 24.'
}

$statePath = Join-Path $sourcePath '.controle/serveur.json'
Require-File $statePath 'Etat du controleur (.controle/serveur.json)'
try { $state = [IO.File]::ReadAllText($statePath) | ConvertFrom-Json }
catch { throw 'Etat du controleur illisible; aucune copie ne sera faite.' }
if ($state.status -ne 'stopped') { throw 'La source doit etre arretee proprement avant la copie.' }
foreach ($identity in @(@($state.supervisorPid, $state.supervisorTicks), @($state.javaPid, $state.javaTicks))) {
    $processId = 0
    if ([int]::TryParse([string]$identity[0], [ref]$processId) -and $processId -gt 0) {
        try {
            $process = Get-Process -Id $processId -ErrorAction Stop
            if ([string]$process.StartTime.ToUniversalTime().Ticks -eq [string]$identity[1]) {
                throw 'Un processus de la source est toujours actif.'
            }
        } catch [Microsoft.PowerShell.Commands.ProcessCommandException] {
            # An absent process means the recorded PID has ended.
        } catch [System.ArgumentException] {
            # An absent process means the recorded PID has ended.
        }
    }
}
Assert-PortAvailable $port

$paperPath = Join-Path $sourcePath 'paper.jar'
Require-File $paperPath 'Paper 26.3'
$sourceJava = Join-Path $sourcePath 'runtime/java/bin/java.exe'
$sourceJavaVersion = Assert-Java25 $sourceJava 'Runtime Java autonome de la source'

$whitelistPath = Join-Path $sourcePath 'whitelist.json'
$opsPath = Join-Path $sourcePath 'ops.json'
Require-File $whitelistPath 'Liste blanche'
Require-File $opsPath 'Liste des operateurs'
try {
    $whitelist = @([IO.File]::ReadAllText($whitelistPath) | ConvertFrom-Json)
    $operators = @([IO.File]::ReadAllText($opsPath) | ConvertFrom-Json)
} catch { throw 'whitelist.json ou ops.json est illisible.' }
$allowedAdmin = @($whitelist | Where-Object { $_.name -ceq 'Marcykyky' })
$configuredAdmin = @($operators | Where-Object { $_.name -ceq 'Marcykyky' -and [int]$_.level -eq 4 })
if ($allowedAdmin.Count -ne 1 -or $configuredAdmin.Count -ne 1 -or $allowedAdmin[0].uuid -ne $configuredAdmin[0].uuid) {
    throw 'Marcykyky doit figurer une seule fois dans la liste blanche et dans ops.json au niveau 4 avec le meme UUID.'
}

$controllerPath = Join-Path $scriptRoot 'rc2/windows/outils/Controle-Nocturne.ps1'
$launcherPath = Join-Path $scriptRoot 'windows/Nocturne.bat'
$consolePath = Join-Path $scriptRoot 'windows/Nocturne-Console.ps1'
Require-File $controllerPath 'Controleur de sauvegarde et restauration'
Require-File $launcherPath 'Lanceur Nocturne.bat'
Require-File $consolePath 'Console Nocturne'
Require-File (Join-Path $sourcePath 'outils/partie-initiale.zip') 'Baseline privee de restauration'

$destinationParent = Split-Path -Parent $destinationPath
if (-not [IO.Directory]::Exists($destinationParent)) { throw "Dossier parent de destination introuvable : $destinationParent" }
$stagingName = '.nocturne-1.0.1-' + [Guid]::NewGuid().ToString('N')
$stagingPath = Join-Path $destinationParent $stagingName
if ([IO.Directory]::Exists($stagingPath) -or [IO.File]::Exists($stagingPath)) { throw 'Chemin temporaire de preparation deja utilise.' }
$published = $false
try {
    New-Item -ItemType Directory -Path $stagingPath | Out-Null
    & robocopy.exe $sourcePath $stagingPath /E /XJ /R:1 /W:1 /NFL /NDL /NP /XD 'logs' 'Sauvegardes' '.controle' /XF 'usercache.json' | Out-Null
    if ($LASTEXITCODE -gt 7) { throw "Copie de l'installation echouee : $LASTEXITCODE" }

    $pluginDir = Join-Path $stagingPath 'plugins'
    New-Item -ItemType Directory -Path $pluginDir -Force | Out-Null
    Get-ChildItem -LiteralPath $pluginDir -File -Filter 'Nocturne*.jar' -ErrorAction SilentlyContinue |
        Remove-Item -Force
    Copy-Item -LiteralPath $jarPath -Destination (Join-Path $pluginDir 'Nocturne-1.0.1.jar')

    Copy-Item -LiteralPath $launcherPath -Destination (Join-Path $stagingPath 'Nocturne.bat') -Force
    Copy-Item -LiteralPath $consolePath -Destination (Join-Path $stagingPath 'Nocturne-Console.ps1') -Force
    Copy-Item -LiteralPath $controllerPath -Destination (Join-Path $stagingPath 'outils/Controle-Nocturne.ps1') -Force

    $propertiesText = [IO.File]::ReadAllText((Join-Path $stagingPath 'server.properties'))
    $propertiesText = [regex]::Replace($propertiesText, '(?m)^motd=.*$', 'motd=Nocturne 1.0.1 - Serveur prive')
    [IO.File]::WriteAllText((Join-Path $stagingPath 'server.properties'), $propertiesText, $utf8)

    $toolTemplate = @'
@echo off
setlocal
cd /d "%~dp0"
chcp 65001 >nul
title Nocturne - outil auxiliaire
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0outils\Controle-Nocturne.ps1" -Action ACTION
set "nocturneExit=%errorlevel%"
echo.
pause
exit /b %nocturneExit%
'@
    foreach ($tool in @(@('Arreter-Nocturne.bat', 'Stop'), @('Sauvegarder-Nocturne.bat', 'Backup'), @('Restaurer-Nocturne.bat', 'Reset'))) {
        [IO.File]::WriteAllText((Join-Path $stagingPath $tool[0]), $toolTemplate.Replace('ACTION', $tool[1]), $utf8)
    }

    $stagingJava = Join-Path $stagingPath 'runtime/java/bin/java.exe'
    $stagingPaper = Join-Path $stagingPath 'paper.jar'
    Require-File $stagingPaper 'Paper copie dans le candidat'
    $stagingJavaVersion = Assert-Java25 $stagingJava 'Runtime Java autonome du candidat'

    $jarHash = (Get-FileHash -LiteralPath (Join-Path $pluginDir 'Nocturne-1.0.1.jar') -Algorithm SHA256).Hash.ToLowerInvariant()
    $packHash = $null
    $pack = Join-Path $stagingPath 'Nocturne-resource-pack.zip'
    if ([IO.File]::Exists($pack)) { $packHash = (Get-FileHash -LiteralPath $pack -Algorithm SHA1).Hash.ToLowerInvariant() }
    $documents = Join-Path $stagingPath 'Documents'
    New-Item -ItemType Directory -Path $documents -Force | Out-Null
    $toolsGuide = @'
# Outils Windows Nocturne 1.0.1

- `Nocturne.bat` ouvre la console interactive de Paper. Tapez `stop` pour un arret propre.
- `Arreter-Nocturne.bat` utilise le controleur de la source et demande un arret propre.
- `Sauvegarder-Nocturne.bat` arrete Paper, cree et verifie une archive complete avec son SHA-256, puis redemarre si le serveur etait actif.
- `Restaurer-Nocturne.bat` exige une confirmation, sauvegarde d'abord l'etat courant, puis restaure la baseline privee `outils/partie-initiale.zip` sans effacer l'ancienne copie.

Gardez ces outils et la baseline uniquement dans cette installation privee. Ne publiez ni le monde, ni les archives, ni les listes de joueurs.
'@
    [IO.File]::WriteAllText((Join-Path $documents 'OUTILS-WINDOWS.md'), $toolsGuide, $utf8)

    $result = [ordered]@{
        version = '1.0.1-candidat'
        address = "127.0.0.1:$port"
        java25 = $true
        javaVersion = $stagingJavaVersion.Trim()
        sourceJavaVersion = $sourceJavaVersion.Trim()
        paperPresent = $true
        onlineMode = $true
        whitelist = $true
        admin = 'Marcykyky (op 4)'
        maxPlayers = [int]$sourceProperties['max-players']
        jarSha256 = $jarHash
        resourcePackSha1 = $packHash
        sourcePreserved = $true
        backupAndRestoreTools = $true
        worldCopiedPrivately = [IO.Directory]::Exists((Join-Path $stagingPath 'world'))
    }
    [IO.File]::WriteAllText((Join-Path $documents 'installation-1.0.1.json'), ($result | ConvertTo-Json -Depth 5), $utf8)

    [IO.Directory]::Move($stagingPath, $destinationPath)
    $published = $true
    $result | ConvertTo-Json -Depth 5
} finally {
    if (-not $published -and [IO.Directory]::Exists($stagingPath)) {
        $resolvedStaging = [IO.Path]::GetFullPath($stagingPath)
        $resolvedParent = [IO.Path]::GetFullPath($destinationParent).TrimEnd($separator) + $separator
        if (-not $resolvedStaging.StartsWith($resolvedParent, [StringComparison]::OrdinalIgnoreCase) -or [IO.Path]::GetFileName($resolvedStaging) -cne $stagingName) {
            throw 'Nettoyage temporaire refuse : chemin de preparation inattendu.'
        }
        Remove-Item -LiteralPath $resolvedStaging -Recurse -Force
    }
}
