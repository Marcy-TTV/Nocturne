param([string]$Target = 'build/qa-1.0.1', [switch]$Recompile)
$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$targetPath = [IO.Path]::GetFullPath((Join-Path $repo $Target))
$utf8 = [Text.UTF8Encoding]::new($false)
if (!$Recompile) {
if (Test-Path -LiteralPath $targetPath) { throw 'Preserver la fixture existante; choisir un nouveau dossier.' }
$sourcePath = Join-Path $repo 'build/paper-v10/official'
New-Item -ItemType Directory -Path $targetPath | Out-Null
foreach ($name in @('world','libraries','versions','cache','config','.paper')) {
    & robocopy (Join-Path $sourcePath $name) (Join-Path $targetPath $name) /E /R:0 /W:0 /NFL /NDL /NJH /NJS /NP /XF session.lock | Out-Null
    if ($LASTEXITCODE -gt 7) { throw "Copy failed: $name" }
}
foreach ($name in @('paper.jar','eula.txt','bukkit.yml','spigot.yml')) {
    Copy-Item -LiteralPath (Join-Path $sourcePath $name) -Destination $targetPath
}
$data = Join-Path $targetPath 'plugins/Nocturne'
New-Item -ItemType Directory -Path $data | Out-Null
Copy-Item (Join-Path $sourcePath 'plugins/Nocturne/arenas.yml') $data
foreach ($name in @('config.yml','messages_fr.yml','roles.yml')) {
    Copy-Item (Join-Path $repo "src/main/resources/$name") $data
}
$utf8 = [Text.UTF8Encoding]::new($false)
$configFile = Join-Path $data 'config.yml'
$configText = [IO.File]::ReadAllText($configFile).Replace('dedicated-auto-join: true','dedicated-auto-join: false').Replace('enabled: true','enabled: false')
[IO.File]::WriteAllText($configFile,$configText,$utf8)
$properties = [IO.File]::ReadAllText((Join-Path $sourcePath 'server.properties')) -replace '(?m)^server-port=.*','server-port=25661'
[IO.File]::WriteAllText((Join-Path $targetPath 'server.properties'),$properties,$utf8)
Copy-Item (Join-Path $repo 'build/libs/Nocturne-1.0.1-dev.jar') (Join-Path $targetPath 'plugins')
}
if (Get-NetTCPConnection -State Listen -LocalPort 25661 -ErrorAction SilentlyContinue) { throw 'Port 25661 occupe.' }
$jdk = 'C:/Program Files/JetBrains/CLion 2026.2.3.1/jbr'
$classes = Join-Path $targetPath 'probe-classes'
New-Item -ItemType Directory -Force -Path $classes | Out-Null
$cp = @((Join-Path $targetPath 'plugins/Nocturne-1.0.1-dev.jar')) + @(Get-ChildItem (Join-Path $targetPath 'libraries') -Filter *.jar -Recurse | ForEach-Object { $_.FullName })
$argsFile = Join-Path $targetPath 'javac.args'
$lines = @('-encoding','UTF-8','--release','25','-classpath',('"'+($cp -join ';')+'"'),'-d',('"'+$classes+'"'),('"'+(Join-Path $PSScriptRoot 'FinalizationProbe.java')+'"'))
[IO.File]::WriteAllLines($argsFile,@($lines | ForEach-Object { $_.Replace('\','/') }),$utf8)
& "$jdk/bin/javac.exe" "@$argsFile"
if ($LASTEXITCODE -ne 0) { throw 'javac failed' }
[IO.File]::WriteAllText((Join-Path $classes 'plugin.yml'),"name: FinalizationProbe`nversion: 1.0`nmain: probe.FinalizationProbe`napi-version: '26.3'`ndepend: [Nocturne]`n",$utf8)
Add-Type -AssemblyName System.IO.Compression.FileSystem
Add-Type -AssemblyName System.IO.Compression
$probeJar = Join-Path $targetPath 'plugins/FinalizationProbe.jar'
if (Test-Path -LiteralPath $probeJar) { Move-Item -LiteralPath $probeJar -Destination (Join-Path $targetPath ('probe-before-'+[guid]::NewGuid()+'.jar')) }
$archive = [IO.Compression.ZipFile]::Open($probeJar, [IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($file in Get-ChildItem -LiteralPath $classes -File -Recurse) {
        $entry = $file.FullName.Substring($classes.Length + 1).Replace('\','/')
        [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($archive,$file.FullName,$entry) | Out-Null
    }
} finally { $archive.Dispose() }
Get-FileHash (Join-Path $targetPath 'plugins/Nocturne-1.0.1-dev.jar') -Algorithm SHA256
