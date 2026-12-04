
param(
    [switch]$BuildOnly,
    [string]$Runtime = (Join-Path $env:LOCALAPPDATA 'Nocturne-V91-UX'),
    [string]$V9Artifact = (Join-Path $env:USERPROFILE '.codex/worktrees/nocturne-v9-arene/Nocturne-main/build/distributions/Nocturne-V9.jar')
)

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$runtimePath = [IO.Path]::GetFullPath($Runtime)
$referenceSha = 'D08B97306A4A3A4EACFF3238EE2E5C2D3CC4790A0426921ECE0BACCE60F80140'
$runtimeJar = Join-Path $runtimePath 'plugins/Nocturne-1.0.0-dev.jar'
$buildDirectory = Join-Path $repo 'build/v91-preview'
$previewJar = Join-Path $buildDirectory 'Nocturne-V91-Preview.jar'
$port = 25597

function Hash-Sha256([string]$Path) {
    $algorithm = [Security.Cryptography.SHA256]::Create()
    $stream = [IO.File]::OpenRead($Path)
    try { [BitConverter]::ToString($algorithm.ComputeHash($stream)).Replace('-', '') }
    finally { $stream.Dispose(); $algorithm.Dispose() }
}
$null = New-Item -ItemType Directory -Force $runtimePath,$buildDirectory
$lock = [IO.File]::Open((Join-Path $runtimePath 'nocturne-v91-preview.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
try {
    if (!(Test-Path -LiteralPath $runtimeJar -PathType Leaf)) {
        if (!(Test-Path -LiteralPath $V9Artifact -PathType Leaf) -or
            (Hash-Sha256 $V9Artifact) -ne $referenceSha) {
            throw 'Le JAR de reference de la V9 (063c813) est introuvable ou different.'
        }
        $lib = New-Item -ItemType Directory -Force (Join-Path $repo 'build/libs')
        $stagedV9 = Join-Path $lib.FullName 'Nocturne-1.0.0-dev.jar'
        if (!(Test-Path -LiteralPath $stagedV9)) { Copy-Item -LiteralPath $V9Artifact -Destination $stagedV9 }
        if ((Hash-Sha256 $stagedV9) -ne $referenceSha) {
            throw 'build/libs contient un autre JAR. La copie de reference V9 est necessaire pour le laboratoire.'
        }
        & (Join-Path $repo 'tools/v9-arena/start-local.ps1') -Runtime $runtimePath -Port $port -TestWithBots -PrepareOnly
        if ($LASTEXITCODE) { throw "Preparation Paper en echec ($LASTEXITCODE)." }
    }
    if ((Hash-Sha256 $runtimeJar) -ne $referenceSha) { throw 'JAR de reference V9 different.' }
    $server = Get-Content -LiteralPath (Join-Path $runtimePath 'server.properties') -Raw | ConvertFrom-StringData
    if ($server['server-ip'] -ne '127.0.0.1' -or $server['server-port'] -ne "$port" -or $server['online-mode'] -ne 'false' -or
        $server['enable-rcon'] -ne 'false') {
        throw 'Le laboratoire requiert une instance Paper dediee, offline, strictement locale sur 127.0.0.1:25597.'
    }

    $jdk = Join-Path $env:LOCALAPPDATA 'Programs/IntelliJ IDEA/jbr'
    if ($env:JAVA_HOME -and (Test-Path -LiteralPath (Join-Path $env:JAVA_HOME 'bin/javac.exe'))) { $jdk = $env:JAVA_HOME }
    $java = Join-Path $jdk 'bin/java.exe'
    $javac = Join-Path $jdk 'bin/javac.exe'
    if (!(Test-Path -LiteralPath $javac -PathType Leaf)) { throw 'JDK 25 introuvable. Renseignez JAVA_HOME.' }
    $classpath = @($runtimeJar) + @(Get-ChildItem -LiteralPath (Join-Path $runtimePath 'libraries') -Filter '*.jar' -Recurse |
        Select-Object -ExpandProperty FullName)
    if (!($classpath | Where-Object { $_ -like '*paper-api-26.3.build.242-stable.jar' })) {
        throw 'API Paper 26.3 build 242 absente de cette instance de comparaison.'
    }
    $sources = Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'src') -Filter '*.java' -Recurse | Select-Object -ExpandProperty FullName
    $staging = New-Item -ItemType Directory (Join-Path $buildDirectory ('compile-' + [guid]::NewGuid().ToString('N')))
    $classes = New-Item -ItemType Directory (Join-Path $staging.FullName 'classes')
    $argsPath = Join-Path $staging.FullName 'javac.args'
    function JavaArgument([string]$value) { '"' + $value.Replace('\','/') + '"' }
    $arguments = @('-encoding','UTF-8','--release','25','-classpath',(JavaArgument ($classpath -join ';')),
        '-d',(JavaArgument $classes.FullName)) + @($sources | ForEach-Object { JavaArgument $_ })
    [IO.File]::WriteAllLines($argsPath,$arguments,[Text.UTF8Encoding]::new($false))
    & $javac "@$argsPath"
    if ($LASTEXITCODE) { throw "Compilation du prototype en echec ($LASTEXITCODE)." }
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'plugin.yml') -Destination $classes.FullName
    Add-Type -AssemblyName System.IO.Compression
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $freshJar = Join-Path $staging.FullName 'prototype.jar'
    $archive = [IO.Compression.ZipFile]::Open($freshJar, [IO.Compression.ZipArchiveMode]::Create)
    try {
        foreach ($file in (Get-ChildItem -LiteralPath $classes.FullName -File -Recurse)) {
            $path = $file.FullName.Substring($classes.FullName.Length + 1).Replace([char]92,[char]47)
            [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive, $file.FullName, $path) | Out-Null
        }
    } finally {
        $archive.Dispose()
    }
    $archive = [IO.Compression.ZipFile]::OpenRead($freshJar)
    try {
        if (!$archive.GetEntry('nocturne/preview/V91Preview.class') -or !$archive.GetEntry('plugin.yml')) {
            throw 'Le JAR du prototype ne contient pas ses entrees de demarrage.'
        }
    } finally {
        $archive.Dispose()
    }
    Copy-Item -LiteralPath $freshJar -Destination $previewJar -Force
    Copy-Item -LiteralPath $previewJar -Destination (Join-Path $runtimePath 'plugins') -Force
    Write-Host "Prototype compile : $previewJar"
    if ($BuildOnly) { return }

    $paper = Join-Path $runtimePath 'paper.jar'
    Write-Host 'Minecraft Java 26.3 : 127.0.0.1:25597'
    Write-Host 'Console : op VOTRE_PSEUDO. Client Minecraft : /ux. Arret : stop.'
    Push-Location $runtimePath
    try {
        & $java '-Xms512M' '-Xmx2G' '-Dterminal.jline=false' '-Dnocturne.localOfflineBots=true' '-Dnocturne.v91.preview=true' -jar $paper --nogui
        if ($LASTEXITCODE) { exit $LASTEXITCODE }
    } finally {
        Pop-Location
    }
} finally {
    $lock.Dispose()
}
