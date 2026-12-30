# Image Docker de ms3-reclamations (atelier Dockerisation : on copie le .jar genere par mvn package)
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/*.jar app.jar
# dossier des logs, monte sur un volume Docker
RUN mkdir -p /app/logs
EXPOSE 8083
ENTRYPOINT ["java", "-jar", "app.jar"]
