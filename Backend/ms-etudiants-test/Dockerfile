# Image Docker de ms-etudiants (atelier Dockerisation : on copie le .jar genere par mvn package)
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/*.jar app.jar
# dossier des logs, monte sur un volume Docker
RUN mkdir -p /app/logs
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
