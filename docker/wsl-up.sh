#!/bin/bash
# Lance UniLearn avec le Docker d'Ubuntu (WSL). Journal : docker/wsl-up.log
cd /mnt/c/Users/21628/Unilearn || exit 1
exec > >(tee docker/wsl-up.log) 2>&1
echo "== $(date) =="
echo "== Docker"
if ! docker info --format 'Docker {{.ServerVersion}}' 2>&1; then echo "DOCKER_KO"; exit 1; fi
echo "== Arret de Keycloak et MongoDB lances hors Docker (fenetres CMD)"
powershell.exe -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { \$_.CommandLine -match 'keycloak-26' } | ForEach-Object { Stop-Process -Id \$_.ProcessId -Force; 'Keycloak arrete : PID ' + \$_.ProcessId }" 2>&1 | tr -d '\r'
taskkill.exe /IM mongod.exe /F 2>&1 | tr -d '\r'
sleep 3
echo "== Conteneurs deja lances (DevOps ?)"
docker ps --format '{{.Names}}  {{.Ports}}'
echo "== Ports utilises (8080 8180 8761 5672 3306 27017)"
for p in 8080 8180 8761 8762 8888 5672 15672 3306 27017 8084 8094 8095 8081; do
  (ss -ltn 2>/dev/null | grep -q ":$p ") && echo "PORT_OCCUPE $p"
done
echo "== .env"
[ -f .env ] || cp .env.example .env
sed -i 's/\r$//' .env
sed -i 's/^DOCKERHUB_USER=.*/DOCKERHUB_USER=akremakrem/' .env
# 3306 deja utilise dans Ubuntu (MySQL DevOps) -> MySQL de MS1 expose sur 3307
sed -i 's/^MS1_MYSQL_PORT=.*/MS1_MYSQL_PORT=3307/' .env
echo "== Jars"
ls Backend/platform/*/target/*.jar Backend/services/*/target/*.jar
echo "== docker compose up -d --build"
echo "== Telechargement des images une par une (reseau WSL instable)"
for img in eclipse-temurin:17-jre mongo:7 postgres:16-alpine rabbitmq:3.13-management mysql:8.0 quay.io/keycloak/keycloak:26.0; do
  for t in 1 2 3 4 5 6 7 8; do
    if docker image inspect "$img" >/dev/null 2>&1; then echo "OK   $img"; break; fi
    echo "PULL $img (essai $t)"
    docker pull -q "$img" && { echo "OK   $img"; break; }
    sleep 5
  done
done
export COMPOSE_PARALLEL_LIMIT=1
for essai in 1 2 3 4; do
  docker compose up -d --build && break
  echo "== echec (reseau ?), nouvel essai $essai dans 10 s"; sleep 10
done
echo "== Etat (attente 90 s pour les healthchecks)"
sleep 90
docker compose ps --format 'table {{.Name}}\t{{.Status}}'
echo "== FIN"
