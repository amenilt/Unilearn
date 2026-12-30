# Pousse toutes les images UniLearn sur Docker Hub
# Prealable : etre connecte (Docker Desktop -> Sign in, ou "docker login" dans un terminal)
# Usage : powershell -ExecutionPolicy Bypass -File docker-push.ps1 -User <ton_nom_docker_hub>
param([Parameter(Mandatory = $true)][string]$User)

$images = "unilearn-eureka", "unilearn-gateway", "unilearn-ms3-reclamations", "unilearn-ms5-duels",
          "unilearn-ms1-cours", "unilearn-ms-etudiants", "unilearn-front"

foreach ($img in $images) {
    # docker tag <image> <username>/<repository>:<tag>  (atelier Dockerisation, partie II)
    docker tag "unilearn/${img}:1.0" "${User}/${img}:1.0"
    docker tag "unilearn/${img}:1.0" "${User}/${img}:latest"
    Write-Host "--- push ${User}/${img}" -ForegroundColor Cyan
    docker push "${User}/${img}:1.0"
    docker push "${User}/${img}:latest"
}
Write-Host "`nTermine : https://hub.docker.com/u/$User" -ForegroundColor Green
