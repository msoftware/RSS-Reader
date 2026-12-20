#!/usr/bin/env sh
# Startet den RSS Reader mit CDS-Archiv für einen schnelleren Start (siehe README, "Schneller Start").
# Beim ersten Aufruf und nach jedem neuen Build wird das JAR nach target/app entpackt und ein
# Trainingslauf erzeugt das Archiv. Weitere Argumente gehen an die Anwendung, z. B. --server.port=9090.
# Der Datenordner liegt wie bei "java -jar" unter ./data im aktuellen Verzeichnis.
set -e
CALLER_DIR=$(pwd)
ROOT=$(cd "$(dirname "$0")/.." && pwd)
JAR="$ROOT/target/rss-reader.jar"
APP="$ROOT/target/app"
if [ ! -f "$JAR" ]; then
  echo "$JAR fehlt. Bitte zuerst ./mvnw package ausführen." >&2
  exit 1
fi
DATA_DIR="-Dreader.data-dir=$CALLER_DIR/data"
if [ ! -f "$APP/rss-reader.jsa" ] || [ "$JAR" -nt "$APP/rss-reader.jsa" ]; then
  rm -rf "$APP"
  java -Djarmode=tools -jar "$JAR" extract --destination "$APP"
  echo "Erzeuge CDS-Archiv (einmalig) ..."
  (cd "$APP" && java -XX:ArchiveClassesAtExit=rss-reader.jsa -Xlog:cds=off -Xlog:cds+dynamic=off \
      -Dspring.context.exit=onRefresh "$DATA_DIR" -jar rss-reader.jar \
      --reader.fetch.scheduler-enabled=false "$@" > cds-training.log 2>&1) \
    || echo "Trainingslauf fehlgeschlagen, starte ohne Archiv (Details: $APP/cds-training.log)" >&2
fi
cd "$APP"
if [ -f rss-reader.jsa ]; then
  exec java -XX:SharedArchiveFile=rss-reader.jsa "$DATA_DIR" -jar rss-reader.jar "$@"
fi
exec java "$DATA_DIR" -jar rss-reader.jar "$@"
