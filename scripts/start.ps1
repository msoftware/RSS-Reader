# Startet den RSS Reader mit CDS-Archiv für einen schnelleren Start (siehe README, "Schneller Start").
# Beim ersten Aufruf und nach jedem neuen Build wird das JAR nach target\app entpackt und ein
# Trainingslauf erzeugt das Archiv. Weitere Argumente gehen an die Anwendung, z. B. --server.port=9090.
# Der Datenordner liegt wie bei "java -jar" unter .\data im aktuellen Verzeichnis.
$ErrorActionPreference = 'Stop'
$callerDir = (Get-Location).Path
$root = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$jar = Join-Path $root 'target\rss-reader.jar'
$app = Join-Path $root 'target\app'
$jsa = Join-Path $app 'rss-reader.jsa'
$dataDir = "-Dreader.data-dir=$(Join-Path $callerDir 'data')"
$appArgs = $args

if (-not (Test-Path $jar)) {
    Write-Error "$jar fehlt. Bitte zuerst .\mvnw.cmd package ausführen."
}

if (-not (Test-Path $jsa) -or (Get-Item $jar).LastWriteTime -gt (Get-Item $jsa).LastWriteTime) {
    if (Test-Path $app) { Remove-Item -Recurse -Force $app }
    & java -Djarmode=tools -jar $jar extract --destination $app
    Write-Host 'Erzeuge CDS-Archiv (einmalig) ...'
    Push-Location $app
    try {
        $ErrorActionPreference = 'Continue'
        & java '-XX:ArchiveClassesAtExit=rss-reader.jsa' '-Xlog:cds=off' '-Xlog:cds+dynamic=off' `
            '-Dspring.context.exit=onRefresh' $dataDir -jar rss-reader.jar `
            '--reader.fetch.scheduler-enabled=false' @appArgs > cds-training.log 2>&1
        if (-not (Test-Path 'rss-reader.jsa')) {
            Write-Warning "Trainingslauf fehlgeschlagen, starte ohne Archiv (Details: $app\cds-training.log)"
        }
    } finally {
        $ErrorActionPreference = 'Stop'
        Pop-Location
    }
}

Set-Location $app
if (Test-Path $jsa) {
    & java '-XX:SharedArchiveFile=rss-reader.jsa' $dataDir -jar rss-reader.jar @appArgs
} else {
    & java $dataDir -jar rss-reader.jar @appArgs
}
exit $LASTEXITCODE
