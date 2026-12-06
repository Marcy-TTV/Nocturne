param([ValidateSet('Start','Run','Stop','Backup','Reset','Minecraft')][string]$Action = 'Start')
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$control = Join-Path $root '.controle'
$statePath = Join-Path $control 'serveur.json'
$utf8 = New-Object Text.UTF8Encoding($false)

function Read-ServerProperties([string]$path) {
    # Paper keeps a write handle on this file while running. Read only, while
    # allowing that existing handle; all property validation below still applies.
    $stream = [IO.File]::Open($path,'Open','Read','ReadWrite')
    $buffer = New-Object IO.MemoryStream
    try { $stream.CopyTo($buffer); $bytes = $buffer.ToArray() }
    finally { $buffer.Dispose(); $stream.Dispose() }
    if ($bytes.Length -ge 3 -and $bytes[0] -eq 0xEF -and $bytes[1] -eq 0xBB -and $bytes[2] -eq 0xBF) {
        throw 'server.properties doit etre UTF-8 sans BOM.'
    }
    $strictUtf8 = New-Object Text.UTF8Encoding($false,$true)
    $text = $strictUtf8.GetString($bytes)
    $values = [Collections.Generic.Dictionary[string,string]]::new([StringComparer]::Ordinal)
    foreach ($line in ($text -split '\r\n|\n|\r')) {
        $index = 0
        # Java Properties whitespace is exactly space, tab and form feed.
        while ($index -lt $line.Length -and [int]$line[$index] -in @(9,12,32)) { $index++ }
        if ($index -eq $line.Length -or $line[$index] -in @('#','!')) { continue }
        $slashes = 0
        for ($tail = $line.Length - 1; $tail -ge 0 -and $line[$tail] -eq '\'; $tail--) { $slashes++ }
        if (($slashes % 2) -ne 0) { throw 'Continuation de ligne refusee dans server.properties.' }
        $start = $index
        while ($index -lt $line.Length -and [int]$line[$index] -notin @(9,12,32,58,61)) { $index++ }
        $key = $line.Substring($start,$index - $start)
        # A safe subset of Java Properties: escaped keys could alias a protected key.
        if (!$key -or $key.IndexOf('\') -ge 0) { throw 'Cle vide ou echappee refusee dans server.properties.' }
        while ($index -lt $line.Length -and [int]$line[$index] -in @(9,12,32)) { $index++ }
        if ($index -lt $line.Length -and $line[$index] -in @('=',':')) { $index++ }
        while ($index -lt $line.Length -and [int]$line[$index] -in @(9,12,32)) { $index++ }
        $value = $line.Substring($index)
        if ($values.ContainsKey($key)) { throw ('Cle dupliquee refusee dans server.properties : ' + $key) }
        $values.Add($key,$value)
    }
    return ,$values
}

$properties = Read-ServerProperties (Join-Path $root 'server.properties')
if (!$properties.ContainsKey('server-ip') -or $properties['server-ip'] -cne '127.0.0.1') { throw 'Cette installation doit rester sur server-ip=127.0.0.1, valeur litterale unique.' }
if (!$properties.ContainsKey('online-mode') -or $properties['online-mode'] -cne 'true') { throw 'Cette installation exige online-mode=true, valeur litterale unique.' }
if (!$properties.ContainsKey('server-port') -or $properties['server-port'] -notmatch '^[0-9]{1,5}$') { throw 'Port local absent ou ambigu dans server.properties.' }
$serverPort = [int]$properties['server-port']
if ($serverPort -lt 1024 -or $serverPort -gt 65535) { throw 'Port local invalide dans server.properties.' }
New-Item -ItemType Directory -Path $control -Force | Out-Null

function Get-Sha256([IO.Stream]$stream) {
    $algorithm = [Security.Cryptography.SHA256]::Create()
    try { return [BitConverter]::ToString($algorithm.ComputeHash($stream)).Replace('-','') }
    finally { $algorithm.Dispose() }
}
function Get-FileSha256([string]$path) {
    $stream = [IO.File]::Open($path,'Open','Read','Read')
    try { return Get-Sha256 $stream }
    finally { $stream.Dispose() }
}

function Read-State {
    if (Test-Path -LiteralPath $statePath) {
        try { return ([IO.File]::ReadAllText($statePath) | ConvertFrom-Json) } catch { return $null }
    }
    return $null
}
function Test-Identity($processId, $ticks) {
    try { $p = Get-Process -Id $processId -ErrorAction Stop; return ($p.StartTime.ToUniversalTime().Ticks.ToString() -eq [string]$ticks) }
    catch { return $false }
}
function Test-Supervisor($state) {
    return ($null -ne $state -and (Test-Identity $state.supervisorPid $state.supervisorTicks))
}
function Wait-Ready {
    $deadline = [DateTime]::UtcNow.AddSeconds(150)
    while ([DateTime]::UtcNow -lt $deadline) {
        $s = Read-State
        if ((Test-Supervisor $s) -and $s.status -eq 'ready') {
            Write-Host ('Nocturne est pret : 127.0.0.1:' + $serverPort + ' (Minecraft Java 26.3).') -ForegroundColor Green
            return
        }
        if ($s -and $s.status -eq 'failed') { throw ('Demarrage en echec. Consultez logs/latest.log et .controle/superviseur-erreur.txt. ' + $s.error) }
        Start-Sleep -Milliseconds 300
    }
    throw 'Demarrage non confirme apres 150 secondes. Consultez logs/latest.log. Ne lancez pas une seconde instance.'
}
function Start-Server {
    $s = Read-State
    if (Test-Supervisor $s) { Wait-Ready; return }
    if ($s -and (Test-Identity $s.javaPid $s.javaTicks)) { throw 'Java est encore actif sans superviseur. Conservez cette instance et consultez les journaux.' }
    $probe = New-Object Net.Sockets.TcpListener([Net.IPAddress]::Loopback, $serverPort)
    try { $probe.Server.ExclusiveAddressUse = $true; $probe.Start() }
    finally { $probe.Stop() }
    # Discard only the state of an instance whose two processes have ended.
    if (Test-Path -LiteralPath $statePath) { Remove-Item -LiteralPath $statePath }
    # Both script and Java live in this folder. No worktree or external runtime.
    $ps = Join-Path $PSHOME 'powershell.exe'
    Start-Process -FilePath $ps -ArgumentList @('-NoProfile','-ExecutionPolicy','Bypass','-File',('"' + $PSCommandPath + '"'),'-Action','Run') -WorkingDirectory $root -WindowStyle Hidden | Out-Null
    Write-Host 'Demarrage de Paper, patientez...'
    Wait-Ready
}
function Stop-Server {
    $s = Read-State
    if (!(Test-Supervisor $s)) {
        if ($s -and (Test-Identity $s.javaPid $s.javaTicks)) { throw 'Java est actif sans controleur : aucun arret brutal ne sera effectue.' }
        Write-Host 'Le serveur est deja arrete.'
        return
    }
    [IO.File]::WriteAllText((Join-Path $control 'stop.request'),[Guid]::NewGuid().ToString(),$utf8)
    Write-Host 'Arret propre et sauvegarde des mondes...'
    $deadline = [DateTime]::UtcNow.AddSeconds(150)
    while ([DateTime]::UtcNow -lt $deadline) {
        $s = Read-State
        if ($null -eq $s) { Start-Sleep -Milliseconds 300; continue }
        if (!(Test-Supervisor $s)) {
            if (Test-Identity $s.javaPid $s.javaTicks) { Start-Sleep -Milliseconds 300; continue }
            if ($s -and $s.status -eq 'failed') { throw 'Arret en erreur : consultez les journaux avant toute restauration.' }
            Write-Host 'Serveur arrete proprement.' -ForegroundColor Green
            return
        }
        Start-Sleep -Milliseconds 300
    }
    throw 'Arret encore en cours. Aucune sauvegarde ni reinitialisation ne sera faite sur des fichiers ouverts.'
}
function Backup-Offline {
    $s = Read-State
    if ((Test-Supervisor $s) -or ($s -and (Test-Identity $s.javaPid $s.javaTicks))) { throw 'La sauvegarde exige un serveur arrete.' }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $backupRoot = Join-Path $root 'Sauvegardes'
    if ([IO.Directory]::Exists($backupRoot) -and (([IO.File]::GetAttributes($backupRoot) -band [IO.FileAttributes]::ReparsePoint) -ne 0)) { throw 'Dossier de sauvegarde lie refuse.' }
    [IO.Directory]::CreateDirectory($backupRoot) | Out-Null
    $stamp = [DateTime]::Now.ToString('yyyy-MM-dd_HH-mm-ss-fff') + '-' + [Guid]::NewGuid().ToString('N').Substring(0,8)
    $archive = Join-Path $backupRoot ('Nocturne-complet-' + $stamp + '.zip')
    $partial = $archive + '.partial'
    $hashPartial = $archive + '.sha256.partial'
    $files = New-Object 'Collections.Generic.List[IO.FileInfo]'
    function Add-BackupFiles([string]$directory) {
        foreach ($item in ([IO.DirectoryInfo]$directory).EnumerateFileSystemInfos()) {
            if ($directory -eq $root -and $item.Name -in @('Sauvegardes','.controle')) { continue }
            if (($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) { throw ('Lien externe refuse : ' + $item.Name) }
            if (($item.Attributes -band [IO.FileAttributes]::Directory) -ne 0) { Add-BackupFiles $item.FullName }
            else { $files.Add([IO.FileInfo]$item) }
        }
    }
    Add-BackupFiles $root
    $manifest = @{}
    $published = $false
    try {
        $zip = [IO.Compression.ZipFile]::Open($partial,'Create')
        try {
            foreach ($file in $files) {
                $name = $file.FullName.Substring($root.Length + 1).Replace('\','/')
                # Deny writers while hashing and copying the same source bytes.
                $source = [IO.File]::Open($file.FullName,'Open','Read','Read')
                try {
                    $length = $source.Length
                    $digest = Get-Sha256 $source
                    $source.Position = 0
                    $entry = $zip.CreateEntry($name,[IO.Compression.CompressionLevel]::Fastest)
                    $target = $entry.Open()
                    try { $source.CopyTo($target) } finally { $target.Dispose() }
                    $manifest.Add($name,@{length=$length;hash=$digest})
                } finally { $source.Dispose() }
            }
        } finally { $zip.Dispose() }
        # Read every compressed byte back, rather than checking only entry count.
        $check = [IO.Compression.ZipFile]::OpenRead($partial)
        try {
            if ($check.Entries.Count -ne $manifest.Count) { throw 'Archive incomplete.' }
            foreach ($entry in $check.Entries) {
                $expected = $manifest[$entry.FullName]
                if ($null -eq $expected -or $entry.Length -ne $expected.length) { throw 'Contenu archive inattendu.' }
                $stream = $entry.Open()
                try { if ((Get-Sha256 $stream) -cne $expected.hash) { throw ('Verification archive echouee : ' + $entry.FullName) } }
                finally { $stream.Dispose() }
            }
        } finally { $check.Dispose() }
        $digest = Get-FileSha256 $partial
        $line = $digest + '  ' + [IO.Path]::GetFileName($archive) + "`r`n"
        [IO.File]::WriteAllText($hashPartial,$line,$utf8)
        if ([IO.File]::ReadAllText($hashPartial) -cne $line) { throw 'Ecriture empreinte incomplete.' }
        [IO.File]::Move($partial,$archive)
        $published = $true
        [IO.File]::Move($hashPartial,($archive + '.sha256'))
        Write-Host ('Sauvegarde complete et verifiee : ' + $archive) -ForegroundColor Green
        return $archive
    } catch {
        # A failed operation must not leave an apparently complete ZIP without its checksum.
        if ($published -and ![IO.File]::Exists($archive + '.sha256')) { [IO.File]::Delete($archive) }
        throw
    } finally {
        if ([IO.File]::Exists($partial)) { [IO.File]::Delete($partial) }
        if ([IO.File]::Exists($hashPartial)) { [IO.File]::Delete($hashPartial) }
    }
}
function Reset-Offline {
    $initial = Join-Path $PSScriptRoot 'partie-initiale.zip'
    if (!(Test-Path -LiteralPath $initial)) { throw 'Copie initiale absente. Aucune reinitialisation effectuee.' }
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $id = [Guid]::NewGuid().ToString('N')
    $stage = Join-Path $control ('restauration-' + $id)
    [IO.Compression.ZipFile]::ExtractToDirectory($initial,$stage)
    foreach ($relative in @('world','plugins/Nocturne')) {
        if (!(Test-Path -LiteralPath (Join-Path $stage $relative))) { throw 'Copie initiale incomplete. Ancienne partie conservee.' }
    }
    # Rename and retain the old data, in addition to the complete ZIP backup.
    $old = Join-Path $control ('avant-reinitialisation-' + $id)
    New-Item -ItemType Directory -Path (Join-Path $old 'plugins') -Force | Out-Null
    foreach ($relative in @('world','plugins/Nocturne')) {
        $target = [IO.Path]::GetFullPath((Join-Path $root $relative))
        if (!$target.StartsWith(($root + '\'),[StringComparison]::OrdinalIgnoreCase)) { throw 'Chemin hors installation.' }
        if (Test-Path -LiteralPath $target) { Move-Item -LiteralPath $target -Destination (Join-Path $old $relative) }
        Move-Item -LiteralPath (Join-Path $stage $relative) -Destination $target
    }
    Write-Host 'Partie et carte initiales restaurees. Compte administrateur conserve.' -ForegroundColor Green
}
function Run-Server {
    $instanceLock = [IO.File]::Open((Join-Path $control 'instance.lock'),'OpenOrCreate','ReadWrite','None')
    $state = [ordered]@{supervisorPid=$PID;supervisorTicks=(Get-Process -Id $PID).StartTime.ToUniversalTime().Ticks.ToString();javaPid=0;javaTicks='';status='starting';error='';startedUtc=[DateTime]::UtcNow.ToString('o')}
    $javaProcess = $null
    $writer = $null
    function Save-State { [IO.File]::WriteAllText($statePath,($state | ConvertTo-Json),$utf8) }
    try {
        $request = Join-Path $control 'stop.request'
        if (Test-Path -LiteralPath $request) { Remove-Item -LiteralPath $request }
        Save-State
        New-Item -ItemType Directory -Path (Join-Path $root 'logs') -Force | Out-Null
        $console = Join-Path $root ('logs/console-' + (Get-Date -Format 'yyyy-MM-dd_HH-mm-ss') + '.log')
        $writer = New-Object IO.StreamWriter($console,$false,$utf8)
        $writer.AutoFlush = $true
        $psi = New-Object Diagnostics.ProcessStartInfo
        $psi.FileName = Join-Path $root 'runtime/java/bin/java.exe'
        $psi.WorkingDirectory = $root
        $psi.Arguments = '-Xms2G -Xmx8G -Dfile.encoding=UTF-8 -Duser.language=fr -Duser.country=FR -Dnocturne.loopbackPack=true -jar paper.jar --nogui'
        $psi.UseShellExecute = $false
        $psi.CreateNoWindow = $true
        $psi.RedirectStandardInput = $true
        $psi.RedirectStandardOutput = $true
        $psi.RedirectStandardError = $true
        $psi.StandardOutputEncoding = $utf8
        $psi.StandardErrorEncoding = $utf8
        $javaProcess = New-Object Diagnostics.Process
        $javaProcess.StartInfo = $psi
        $javaProcess.Start() | Out-Null
        $javaProcess.StandardInput.AutoFlush = $true
        $state.javaPid = $javaProcess.Id
        $state.javaTicks = $javaProcess.StartTime.ToUniversalTime().Ticks.ToString()
        Save-State
        $stdout = $javaProcess.StandardOutput.ReadLineAsync()
        $stderr = $javaProcess.StandardError.ReadLineAsync()
        $stopSent = $false
        while (!$javaProcess.HasExited) {
            foreach ($streamName in @('stdout','stderr')) {
                $task = Get-Variable -Name $streamName -ValueOnly
                $count = 0
                while ($task -and $task.IsCompleted -and $count -lt 500) {
                    $line = $task.GetAwaiter().GetResult()
                    if ($null -eq $line) { $task = $null; break }
                    $writer.WriteLine($line)
                    if ($line -match 'Done \([\d.,]+s\)!') { $state.status = 'ready'; Save-State }
                    $reader = if ($streamName -eq 'stdout') { $javaProcess.StandardOutput } else { $javaProcess.StandardError }
                    $task = $reader.ReadLineAsync()
                    $count++
                }
                Set-Variable -Name $streamName -Value $task
            }
            if (!$stopSent -and (Test-Path -LiteralPath $request)) {
                $state.status = 'stopping'; Save-State
                $javaProcess.StandardInput.WriteLine('stop')
                $stopSent = $true
                Remove-Item -LiteralPath $request
            }
            Start-Sleep -Milliseconds 100
        }
        # Drain both streams after a clean Java exit.
        foreach ($pair in @(@($stdout,$javaProcess.StandardOutput),@($stderr,$javaProcess.StandardError))) {
            if ($pair[0]) { $line = $pair[0].GetAwaiter().GetResult(); if ($null -ne $line) { $writer.WriteLine($line) } }
            $tail = $pair[1].ReadToEnd(); if ($tail) { $writer.Write($tail) }
        }
        $state.status = if ($javaProcess.ExitCode -eq 0 -and $stopSent) { 'stopped' } else { 'failed' }
        $state.error = if ($state.status -eq 'failed') { 'Sortie Java inattendue : ' + $javaProcess.ExitCode } else { '' }
        Save-State
    } catch {
        $state.status = 'failed'; $state.error = $_.Exception.Message
        [IO.File]::WriteAllText((Join-Path $control 'superviseur-erreur.txt'),($_ | Out-String),$utf8)
        if ($javaProcess -and !$javaProcess.HasExited) {
            try { $javaProcess.StandardInput.WriteLine('stop'); $javaProcess.WaitForExit(90000) | Out-Null } catch { }
        }
        Save-State
    } finally {
        if ($writer) { $writer.Dispose() }
        if ($javaProcess) { $javaProcess.Dispose() }
        $instanceLock.Dispose()
    }
}

if ($Action -eq 'Run') { Run-Server; exit }
if ($Action -eq 'Minecraft') {
    Write-Host 'Minecraft officiel : selectionnez Minecraft Java 26.3, puis Jouer.'
    Write-Host ('Multijoueur > Connexion directe > 127.0.0.1:' + $serverPort + '. Acceptez le pack Nocturne.')
    Start-Process -FilePath 'explorer.exe' -ArgumentList 'shell:AppsFolder\Microsoft.4297127D64EC6_8wekyb3d8bbwe!Minecraft'
    exit
}
$operationLock = $null
try {
    try { $operationLock = [IO.File]::Open((Join-Path $control 'operation.lock'),'OpenOrCreate','ReadWrite','None') }
    catch { throw 'Une autre operation Nocturne est deja en cours. Attendez sa fin.' }
    switch ($Action) {
        'Start' { Start-Server }
        'Stop' { Stop-Server }
        'Backup' {
            $wasRunning = Test-Supervisor (Read-State)
            Stop-Server
            try { $null = Backup-Offline } finally { if ($wasRunning) { Start-Server } }
        }
        'Reset' {
            Write-Host 'Cette operation arrete la partie et restaure le village et les reglages initiaux.' -ForegroundColor Yellow
            Write-Host 'Une sauvegarde COMPLETE sera creee avant toute restauration.'
            $answer = Read-Host 'Tapez REINITIALISER pour confirmer (sinon Entree pour annuler)'
            if ($answer -cne 'REINITIALISER') { Write-Host 'Reinitialisation annulee.'; break }
            $wasRunning = Test-Supervisor (Read-State)
            Stop-Server
            $null = Backup-Offline
            Reset-Offline
            if ($wasRunning) { Start-Server }
        }
    }
} catch {
    Write-Host ('ERREUR : ' + $_.Exception.Message) -ForegroundColor Red
    exit 1
} finally { if ($operationLock) { $operationLock.Dispose() } }
