param(
    [Parameter(Mandatory = $true)][string]$Root,
    [ValidateRange(1, 16)][int]$MinimumMemoryGb = 2,
    [ValidateRange(2, 24)][int]$MaximumMemoryGb = 8
)

$ErrorActionPreference = 'Stop'
trap {
    Write-Host "Nocturne : $($_.Exception.Message)" -ForegroundColor Red
    exit 1
}
$rootPath = [IO.Path]::GetFullPath($Root)
if (-not [IO.Directory]::Exists($rootPath)) { throw "Installation introuvable : $rootPath" }
$lockPath = Join-Path $rootPath '.nocturne-console.lock'
$lockProbe = $null
try {
    try { $lockProbe = [IO.File]::Open($lockPath, [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None) }
    catch [IO.IOException] { throw 'Nocturne est deja lance dans cette installation.' }
} finally {
    if ($lockProbe) { $lockProbe.Dispose() }
}

function Read-Properties([string]$path) {
    $values = @{}
    foreach ($line in [IO.File]::ReadAllLines($path)) {
        if ([string]::IsNullOrWhiteSpace($line) -or $line.TrimStart().StartsWith('#')) { continue }
        $pair = $line -split '[=:]', 2
        if ($pair.Count -ne 2) { continue }
        $key = $pair[0].Trim(); $value = $pair[1].Trim()
        if ($values.ContainsKey($key)) { throw "Propriete dupliquee : $key" }
        $values[$key] = $value
    }
    return $values
}

$propertiesPath = Join-Path $rootPath 'server.properties'
if (-not [IO.File]::Exists($propertiesPath)) { throw 'server.properties est absent.' }
$properties = Read-Properties $propertiesPath
if ($properties['server-ip'] -cne '127.0.0.1') { throw 'Nocturne exige server-ip=127.0.0.1 pour rester derriere le tunnel.' }
if ($properties['online-mode'] -cne 'true') { throw 'Nocturne exige online-mode=true.' }
if ($properties['white-list'] -cne 'true') { throw 'Nocturne exige white-list=true.' }
if ($MinimumMemoryGb -gt $MaximumMemoryGb) { throw 'La memoire minimale doit etre inferieure ou egale a la memoire maximale.' }
$port = 0
if (-not [int]::TryParse($properties['server-port'], [Globalization.NumberStyles]::Integer, [Globalization.CultureInfo]::InvariantCulture, [ref]$port) -or $port -lt 1024 -or $port -gt 65535) {
    throw 'server-port doit etre un port local compris entre 1024 et 65535.'
}

$java = Join-Path $rootPath 'runtime/java/bin/java.exe'
if (-not [IO.File]::Exists($java)) { $java = (Get-Command java.exe -ErrorAction SilentlyContinue).Source }
if ([string]::IsNullOrWhiteSpace($java) -or -not [IO.File]::Exists($java)) { throw 'Java 25 est introuvable (runtime/java/bin/java.exe ou PATH).' }
$javaProbe = [Diagnostics.ProcessStartInfo]::new()
$javaProbe.FileName = $java
$javaProbe.Arguments = '-version'
$javaProbe.UseShellExecute = $false
$javaProbe.RedirectStandardOutput = $true
$javaProbe.RedirectStandardError = $true
$javaProcess = [Diagnostics.Process]::Start($javaProbe)
$javaStdout = $javaProcess.StandardOutput.ReadToEnd()
$javaStderr = $javaProcess.StandardError.ReadToEnd()
$javaProcess.WaitForExit()
$javaVersion = [string]::Join([Environment]::NewLine, @($javaStdout, $javaStderr)).Trim()
if ($javaProcess.ExitCode -ne 0 -or $javaVersion -notmatch '(?im)(?:version\s+"?25(?:[.+\-\s]|$)|openjdk\s+25(?:[.+\-\s]|$))') {
    throw "Le serveur exige Java 25. Version detectee : $javaVersion"
}
$paper = Join-Path $rootPath 'paper.jar'
if (-not [IO.File]::Exists($paper)) { throw 'paper.jar est absent.' }

$lock = $null
try {
    try { $lock = [IO.File]::Open($lockPath, [IO.FileMode]::OpenOrCreate, [IO.FileAccess]::ReadWrite, [IO.FileShare]::None) }
    catch [IO.IOException] { throw 'Nocturne est deja lance dans cette installation.' }

    $probe = New-Object Net.Sockets.TcpListener([Net.IPAddress]::Loopback, $port)
    try { $probe.Server.ExclusiveAddressUse = $true; $probe.Start() }
    catch [Net.Sockets.SocketException] { throw "Le port local $port est deja utilise. Verifiez Paper ou un autre service." }
    finally { if ($probe) { $probe.Stop() } }

    $psi = [Diagnostics.ProcessStartInfo]::new()
    $psi.FileName = $java
    $psi.WorkingDirectory = $rootPath
    $psi.UseShellExecute = $false
    $psi.Arguments = "-Xms${MinimumMemoryGb}G -Xmx${MaximumMemoryGb}G -Dfile.encoding=UTF-8 -Duser.language=fr -Duser.country=FR -jar paper.jar --nogui"
    # No redirection: Paper owns this console, shows live logs and receives keyboard commands.
    $server = [Diagnostics.Process]::Start($psi)
    Write-Host "Nocturne 1.0.1 candidat - console Paper active sur 127.0.0.1:$port" -ForegroundColor Green
    Write-Host "Tunnel Playit : destination locale 127.0.0.1:$port; conservez son adresse publique actuelle." -ForegroundColor Cyan
    Write-Host 'Tapez stop dans la console pour arreter proprement.' -ForegroundColor Yellow
    $server.WaitForExit()
    exit $server.ExitCode
}
finally {
    if ($lock) { $lock.Dispose() }
}
