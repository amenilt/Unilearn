# Eureka Server (annuaire des services)
# Construire d'abord le jar :  mvn -f backend/pom.xml -pl platform/eureka-server -am -DskipTests package
FROM eclipse-temurin:17-jre

# curl : utilise par le healthcheck de docker-compose (/actuator/health)
RUN apt-get update && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app
COPY target/eureka-server-1.0.0-SNAPSHOT.jar app.jar

# journaux de l'application (volume Docker)
VOLUME /app/logs
EXPOSE 8761

ENV JAVA_OPTS=""
# "$@" : les arguments "command:" de docker-compose sont passes a Spring Boot
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar \"$@\"", "--"]
