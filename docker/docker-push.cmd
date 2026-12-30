@echo off
title UniLearn - push des images sur DockerHub
cd /d "%~dp0.."
set /p DOCKERHUB_USER=Nom d'utilisateur DockerHub : 
docker login -u %DOCKERHUB_USER% || goto erreur
call mvn -f backend\pom.xml -DskipTests package || goto erreur
docker compose build || goto erreur
rem eureka-2 et ms4-forum-2 utilisent les memes images que eureka-1 et ms4-forum-1
docker compose push config-server eureka-1 notification-service ms1-courses ms4-forum-1 gateway || goto erreur
echo.
echo Images poussees : https://hub.docker.com/u/%DOCKERHUB_USER%
pause
exit /b 0
:erreur
echo ***** ERREUR *****
pause
exit /b 1
