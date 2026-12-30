# MS4 Forum (Akrem) - modele Documentation/Integration/Dockerfile.template
# Avant : mvn clean package -DskipTests   (le jar est cree dans target/)
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/*.jar app.jar
RUN mkdir -p /app/logs
EXPOSE 8084
ENTRYPOINT ["java", "-jar", "app.jar"]
