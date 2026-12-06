param(
    [Parameter(Mandatory=$true)][string]$InheritedModulePath,
    [string]$Rc1Controller,
    [string]$OutputDirectory
)
$ErrorActionPreference = 'Stop'
if (!$OutputDirectory) { $OutputDirectory = Join-Path $PSScriptRoot '../../build/rc2-windows' }
Add-Type -AssemblyName System.IO.Compression.FileSystem
$utf8 = New-Object Text.UTF8Encoding($false)
$fixtureRoot = Join-Path ([IO.Path]::GetTempPath()) ('Nocturne RC2 ' + [char]0xE9 + ' espaces ' + [Guid]::NewGuid().ToString('N'))
[IO.Directory]::CreateDirectory($fixtureRoot) | Out-Null
[IO.Directory]::CreateDirectory($OutputDirectory) | Out-Null
$results = New-Object 'Collections.Generic.List[object]'

function Assert([bool]$condition,[string]$message) { if (!$condition) { throw $message } }
function New-Fixture([string]$name) {
    $root = Join-Path $fixtureRoot $name
    [IO.Directory]::CreateDirectory($root) | Out-Null
    Copy-Item -LiteralPath (Join-Path $PSScriptRoot 'windows/outils') -Destination $root -Recurse
    Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'windows') -Filter '*.bat' | Copy-Item -Destination $root
    [IO.File]::WriteAllText((Join-Path $root 'server.properties'),"server-ip=127.0.0.1`r`nserver-port=25630`r`nonline-mode=true`r`n",$utf8)
    [IO.Directory]::CreateDirectory((Join-Path $root 'world')) | Out-Null
    [IO.File]::WriteAllText((Join-Path $root 'world/temoin.txt'),'donnees initiales ' + [char]0xE9,$utf8)
    return $root
}
function Invoke-Fixture([string]$root,[string]$action='Backup',[bool]$bat=$false,[string]$inputText='') {
    $psi = New-Object Diagnostics.ProcessStartInfo
    if ($bat) {
        $psi.FileName = Join-Path $env:SystemRoot 'System32/cmd.exe'
        $psi.Arguments = '/d /c ""' + (Join-Path $root '05 - Sauvegarder le serveur.bat') + '""'
    } else {
        $psi.FileName = Join-Path $env:SystemRoot 'System32/WindowsPowerShell/v1.0/powershell.exe'
        $psi.Arguments = '-NoLogo -NoProfile -ExecutionPolicy Bypass -File "' + (Join-Path $root 'outils/Controle-Nocturne.ps1') + '" -Action ' + $action
    }
    $psi.WorkingDirectory = $root
    $psi.UseShellExecute = $false
    $psi.CreateNoWindow = $true
    $psi.RedirectStandardOutput = $true
    $psi.RedirectStandardError = $true
    $psi.RedirectStandardInput = $true
    $psi.StandardOutputEncoding = $utf8
    $psi.StandardErrorEncoding = $utf8
    $psi.EnvironmentVariables['PSModulePath'] = $InheritedModulePath
    $p = [Diagnostics.Process]::Start($psi)
    $outTask = $p.StandardOutput.ReadToEndAsync()
    $errTask = $p.StandardError.ReadToEndAsync()
    $p.StandardInput.WriteLine($inputText)
    $p.StandardInput.Close()
    if (!$p.WaitForExit(30000)) { $p.Kill(); throw 'Timeout fixture (30 s)' }
    $result = [pscustomobject]@{exitCode=$p.ExitCode;stdout=$outTask.GetAwaiter().GetResult();stderr=$errTask.GetAwaiter().GetResult()}
    $p.Dispose()
    return $result
}
function Check-Backup([string]$root) {
    $archives = @(Get-ChildItem -LiteralPath (Join-Path $root 'Sauvegardes') -Filter '*.zip')
    Assert ($archives.Count -gt 0) 'Aucune archive'
    foreach ($archive in $archives) {
        $sha = [Security.Cryptography.SHA256]::Create()
        $stream = [IO.File]::OpenRead($archive.FullName)
        try { $hash = [BitConverter]::ToString($sha.ComputeHash($stream)).Replace('-','') }
        finally { $stream.Dispose(); $sha.Dispose() }
        $expected = $hash + '  ' + $archive.Name + "`r`n"
        Assert ([IO.File]::ReadAllText($archive.FullName + '.sha256') -ceq $expected) 'Empreinte differente'
        $zip = [IO.Compression.ZipFile]::OpenRead($archive.FullName)
        try {
            Assert (@($zip.Entries | Where-Object { $_.FullName -match '^(Sauvegardes|\.controle)/' }).Count -eq 0) 'Inclusion des sauvegardes/controle'
            $entry = $zip.GetEntry('world/temoin.txt')
            Assert ($null -ne $entry) 'Temoin absent'
            $reader = New-Object IO.StreamReader($entry.Open(),$utf8)
            try { Assert ($reader.ReadToEnd() -ceq [IO.File]::ReadAllText((Join-Path $root 'world/temoin.txt'))) 'Contenu archive incorrect' }
            finally { $reader.Dispose() }
        } finally { $zip.Dispose() }
    }
    Assert (@(Get-ChildItem -LiteralPath (Join-Path $root 'Sauvegardes') -Filter '*.partial').Count -eq 0) 'Fichier partiel residue'
    return $archives.Count
}
function Record([string]$name,[object]$data) { $results.Add([pscustomobject]@{scenario=$name;passed=$true;evidence=$data}) }

if ($Rc1Controller) {
    $red = New-Fixture 'reproduction RC1'
    Copy-Item -LiteralPath $Rc1Controller -Destination (Join-Path $red 'outils/Controle-Nocturne.ps1') -Force
    [IO.Directory]::CreateDirectory((Join-Path $red 'Sauvegardes')) | Out-Null
    $r = Invoke-Fixture $red
    Assert ($r.exitCode -eq 1 -and $r.stdout -match 'Get-FileHash') 'RC1: echec Get-FileHash non reproduit'
    Assert (@(Get-ChildItem -LiteralPath (Join-Path $red 'Sauvegardes') -Filter '*.zip').Count -eq 1) 'RC1: ZIP orphelin attendu'
    Assert (@(Get-ChildItem -LiteralPath (Join-Path $red 'Sauvegardes') -Filter '*.sha256').Count -eq 0) 'RC1: empreinte inattendue'
    Record 'RC1 rouge: module herite incompatible, ZIP sans empreinte' $r
}
$direct = New-Fixture 'script direct modules herites'
$r = Invoke-Fixture $direct
Assert ($r.exitCode -eq 0) ('Script direct: ' + $r.stdout + $r.stderr)
Record 'RC2 script direct, environnement initial QA, accents et espaces' @{process=$r;archives=(Check-Backup $direct)}
$bat = New-Fixture 'lanceur CMD modules herites'
$r = Invoke-Fixture $bat 'Backup' $true
Assert ($r.exitCode -eq 0) ('Lanceur: ' + $r.stdout + $r.stderr)
Record 'RC2 BAT 05 depuis CMD et modules herites' @{process=$r;archives=(Check-Backup $bat)}
$r = Invoke-Fixture $bat 'Backup' $true
Assert ($r.exitCode -eq 0) 'Seconde sauvegarde echouee'
Assert ((Check-Backup $bat) -eq 2) 'Deux archives distinctes attendues'
Record 'Sauvegardes successives sans inclusion recursive' $r
$locked = New-Fixture 'source verrouillee'
$lock = [IO.File]::Open((Join-Path $locked 'world/temoin.txt'),'Open','ReadWrite','None')
try { $r = Invoke-Fixture $locked 'Backup' $true } finally { $lock.Dispose() }
Assert ($r.exitCode -eq 1) 'Une source verrouillee doit faire echouer le BAT'
Assert (@(Get-ChildItem -LiteralPath (Join-Path $locked 'Sauvegardes') -File).Count -eq 0) 'Archive partielle laissee apres erreur'
Assert ([IO.File]::ReadAllText((Join-Path $locked 'world/temoin.txt')) -ceq ('donnees initiales ' + [char]0xE9)) 'Source modifiee apres erreur'
Record 'Erreur de lecture: code non nul, aucune sauvegarde incomplete' $r
$linked = New-Fixture 'lien externe'
$outside = Join-Path $fixtureRoot 'donnees hors serveur'
[IO.Directory]::CreateDirectory($outside) | Out-Null
[IO.File]::WriteAllText((Join-Path $outside 'prive.txt'),'ne pas inclure',$utf8)
$junction = Join-Path $linked 'jonction'
$null = & (Join-Path $env:SystemRoot 'System32/cmd.exe') /d /c "mklink /J `"$junction`" `"$outside`""
Assert ([IO.Directory]::Exists($junction)) 'Creation jonction de test impossible'
$r = Invoke-Fixture $linked
Assert ($r.exitCode -eq 1 -and $r.stdout -match 'Lien externe refuse') 'Jonction externe non refusee'
Assert (@(Get-ChildItem -LiteralPath (Join-Path $linked 'Sauvegardes') -File).Count -eq 0) 'Archive creee avec jonction'
Record 'Jonction externe refusee avant parcours' $r
$invalid = New-Fixture 'adresse non locale'
[IO.File]::WriteAllText((Join-Path $invalid 'server.properties'),"server-ip=0.0.0.0`r`nserver-port=25630`r`n",$utf8)
$r = Invoke-Fixture $invalid
Assert ($r.exitCode -ne 0 -and $r.stderr -match '127.0.0.1') 'Adresse non locale acceptee'
Record 'Configuration non locale refusee' $r
$baseProperties = "server-ip=127.0.0.1`r`nserver-port=25630`r`nonline-mode=true`r`n"
$propertyCases = @(
    @{name='Proprietes normales uniques';text=$baseProperties;allowed=$true},
    @{name='Separateurs Java Properties et commentaires';text="  # commentaire`r`n`t! commentaire`r`n`tserver-ip : 127.0.0.1`r`n server-port`t25630`r`n online-mode = true`r`ngenerator-settings={\""biome\"":\""minecraft\:plains\""}`r`n";allowed=$true},
    @{name='Doublon server-ip contradictoire';text=($baseProperties+"server-ip=0.0.0.0`r`n");error='dupliquee'},
    @{name='Doublon server-ip identique';text=($baseProperties+"server-ip=127.0.0.1`r`n");error='dupliquee'},
    @{name='Alias server-ip espaces et deux-points';text=($baseProperties+" server-ip : 0.0.0.0`r`n");error='dupliquee'},
    @{name='Alias server-ip Unicode echappe';text=($baseProperties+'server\u002dip=0.0.0.0');error='echappee'},
    @{name='Alias server-ip tiret echappe';text=($baseProperties+'server\-ip=0.0.0.0');error='echappee'},
    @{name='Doublon online-mode contradictoire';text=($baseProperties+"online-mode=false`r`n");error='dupliquee'},
    @{name='Alias online-mode Unicode echappe';text=($baseProperties+'online\u002dmode=false');error='echappee'},
    @{name='Authentification officielle desactivee';text="server-ip=127.0.0.1`r`nserver-port=25630`r`nonline-mode=false`r`n";error='online-mode=true'},
    @{name='Authentification officielle absente';text="server-ip=127.0.0.1`r`nserver-port=25630`r`n";error='online-mode=true'},
    @{name='Continuation masquant une propriete';text=($baseProperties+"padding=abc\`r`nserver-ip=0.0.0.0`r`n");error='Continuation'},
    @{name='Doublon server-port avec separateur alternatif';text=($baseProperties+"server-port : 25565`r`n");error='dupliquee'},
    @{name='Valeur reseau echappee refusee';text="server-ip=127.0.0.\u0031`r`nserver-port=25630`r`nonline-mode=true`r`n";error='127.0.0.1'},
    @{name='BOM UTF8 refuse';text=([string][char]0xFEFF+$baseProperties);error='BOM'}
)
foreach ($case in $propertyCases) {
    $fixture = New-Fixture $case.name
    [IO.File]::WriteAllText((Join-Path $fixture 'server.properties'),$case.text,$utf8)
    $r = Invoke-Fixture $fixture 'Stop'
    if ($case.allowed) {
        Assert ($r.exitCode -eq 0 -and $r.stdout -match 'deja arrete') ('Proprietes valides refusees : ' + $case.name + $r.stderr)
    } else {
        Assert ($r.exitCode -ne 0 -and $r.stderr -match [regex]::Escape($case.error)) ('Configuration dangereuse acceptee : ' + $case.name)
        Assert (![IO.Directory]::Exists((Join-Path $fixture '.controle'))) ('Validation tardive : ' + $case.name)
    }
    Assert (![IO.Directory]::Exists((Join-Path $fixture 'Sauvegardes'))) ('Operation inattendue : ' + $case.name)
    Record $case.name $r
}
$stop = New-Fixture 'arret et annulation'
$r = Invoke-Fixture $stop 'Stop'
Assert ($r.exitCode -eq 0 -and $r.stdout -match 'deja arrete') 'Arret hors ligne incorrect'
Record 'Lanceur arret sur instance deja arretee' $r
$r = Invoke-Fixture $stop 'Reset'
Assert ($r.exitCode -eq 0 -and $r.stdout -match 'annulee') 'Annulation reset incorrecte'
Assert (![IO.Directory]::Exists((Join-Path $stop 'Sauvegardes'))) 'Annulation a cree une sauvegarde'
Record 'Reinitialisation annulee sans modification des donnees' $r
$reset = New-Fixture 'reinitialisation confirmee'
[IO.Directory]::CreateDirectory((Join-Path $reset 'plugins/Nocturne')) | Out-Null
[IO.File]::WriteAllText((Join-Path $reset 'plugins/Nocturne/config.yml'),'ancienne configuration',$utf8)
$initial = Join-Path $fixtureRoot 'copie initiale autorisee'
[IO.Directory]::CreateDirectory((Join-Path $initial 'world')) | Out-Null
[IO.Directory]::CreateDirectory((Join-Path $initial 'plugins/Nocturne')) | Out-Null
[IO.File]::WriteAllText((Join-Path $initial 'world/temoin.txt'),'monde initial',$utf8)
[IO.File]::WriteAllText((Join-Path $initial 'plugins/Nocturne/config.yml'),'configuration initiale',$utf8)
[IO.Compression.ZipFile]::CreateFromDirectory($initial,(Join-Path $reset 'outils/partie-initiale.zip'))
$r = Invoke-Fixture $reset 'Reset' $false 'REINITIALISER'
Assert ($r.exitCode -eq 0) ('Reinitialisation: ' + $r.stdout + $r.stderr)
Assert ([IO.File]::ReadAllText((Join-Path $reset 'world/temoin.txt')) -ceq 'monde initial') 'Monde initial non restaure'
Assert ([IO.File]::ReadAllText((Join-Path $reset 'plugins/Nocturne/config.yml')) -ceq 'configuration initiale') 'Configuration initiale non restauree'
$old = @(Get-ChildItem -LiteralPath (Join-Path $reset '.controle') -Directory -Filter 'avant-reinitialisation-*')
Assert ($old.Count -eq 1) 'Donnees precedentes non conservees'
Assert ([IO.File]::ReadAllText((Join-Path $old[0].FullName 'world/temoin.txt')) -ceq ('donnees initiales ' + [char]0xE9)) 'Ancien monde modifie'
$archives = @(Get-ChildItem -LiteralPath (Join-Path $reset 'Sauvegardes') -Filter '*.zip')
Assert ($archives.Count -eq 1 -and [IO.File]::Exists($archives[0].FullName + '.sha256')) 'Sauvegarde avant reset absente'
Record 'Reinitialisation confirmee sur fixture, sauvegarde et anciens fichiers conserves' $r
Assert (@(Get-ChildItem -LiteralPath (Join-Path $PSScriptRoot 'windows') -Filter '*.bat').Count -eq 5) 'Les cinq lanceurs sont requis'
$report = [pscustomobject]@{generatedUtc=[DateTime]::UtcNow.ToString('o');fixtureRoot=$fixtureRoot;inheritedModulePath=$InheritedModulePath;passed=$results.Count;failed=0;scenarios=@($results.ToArray())}
$json = $report | ConvertTo-Json -Depth 8
[IO.File]::WriteAllText((Join-Path $OutputDirectory 'windows-launchers-results.json'),$json,$utf8)
$json
