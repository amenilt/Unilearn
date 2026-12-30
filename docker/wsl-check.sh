#!/bin/bash
cd /mnt/c/Users/21628/Unilearn
{
echo "== Demarrage des conteneurs (restart: unless-stopped), attente 120 s"
docker compose up -d >/dev/null 2>&1
sleep 120
docker compose ps --format 'table {{.Name}}\t{{.Status}}'
echo "== IP WSL"; hostname -I
echo "== Depuis WSL"
for p in 8761 8762 8080 8180 15672 8084 8094 8095 8081 8888; do
  printf "%s -> %s\n" $p "$(curl -s -o /dev/null -m 5 -w %{http_code} http://localhost:$p/)"
done
echo "== Gateway /api/questions (sans jeton)"; curl -s -o /dev/null -m 5 -w "%{http_code}\n" http://localhost:8080/api/questions
echo "== Gateway hello x4"; for i in 1 2 3 4; do curl -s -m 5 http://localhost:8080/api/questions/hello; echo; done
echo "== /etc/wsl.conf"; cat /etc/wsl.conf 2>/dev/null
} > docker/wsl-check.log 2>&1
