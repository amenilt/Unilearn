@echo off
title UniLearn - docker compose up
cd /d "%~dp0.."
if not exist .env copy .env.example .env
echo === 1. Construction des jars (Maven) ===
call mvn -f backend\pom.xml -DskipTests package || goto erreur
echo === 2. Construction des images et demarrage ===
docker compose up -d --build || goto erreur
docker compose ps
echo.
echo Eureka   : http://localhost:8761   et http://localhost:8762
echo Gateway  : http://localhost:8080/swagger-ui.html
echo Keycloak : http://localhost:8180   (admin / voir .env)
echo RabbitMQ : http://localhost:15672  (guest / guest)
pause
exit /b 0
:erreur
echo ***** ERREUR *****
pause
exit /b 1
