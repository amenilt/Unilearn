@echo off
title UniLearn - push des images sur DockerHub
cd /d "%~dp0.."
if not exist .env copy .env.example .env
set DOCKERHUB_USER=akremakrem
set /p DOCKERHUB_USER=Compte DockerHub [akremakrem] : 
docker login -u %DOCKERHUB_USER% || goto erreur
set "MVN="
for /d %%D in ("%USERPROFILE%\.unilearn-tools\apache-maven-*") do set "MVN=%%D\bin\mvn.cmd"
if not defined MVN ( where mvn >nul 2>nul && set "MVN=mvn" )
set "MAVEN_OPTS=-Djavax.net.ssl.trustStoreType=Windows-ROOT"
call "%MVN%" -f backend\pom.xml -DskipTests package || goto erreur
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
