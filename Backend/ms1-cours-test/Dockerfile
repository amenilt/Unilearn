# Image Docker de ms1-cours (atelier Dockerisation : on copie le .jar genere par mvn package)
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/*.jar app.jar
# dossier des logs, monte sur un volume Docker
RUN mkdir -p /app/logs
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
