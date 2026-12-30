#!/bin/bash
cd /mnt/c/Users/21628/Unilearn || exit 1
echo "=================================================="
echo " Connexion a DockerHub (compte akremakrem)"
echo " Password = collez votre ACCESS TOKEN DockerHub"
echo " (clic droit pour coller, rien ne s'affiche : normal)"
echo "=================================================="
for t in 1 2 3; do docker login -u akremakrem && break; done
echo "== Push des images (reseau lent : plusieurs essais)"
for svc in config-server eureka-1 notification-service ms1-courses ms4-forum-1 gateway; do
  for t in 1 2 3 4 5 6; do
    echo "PUSH $svc (essai $t)"
    DOCKERHUB_USER=akremakrem docker compose push "$svc" && { echo "OK   $svc"; break; }
    sleep 5
  done
done 2>&1 | tee docker/wsl-push.log
echo "== Images sur DockerHub : https://hub.docker.com/u/akremakrem" | tee -a docker/wsl-push.log
