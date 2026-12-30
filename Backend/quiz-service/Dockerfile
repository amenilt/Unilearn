# Image du service : on copie le jar construit par Maven (IntelliJ > Maven > Lifecycle > package)
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY target/*.jar app.jar
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
