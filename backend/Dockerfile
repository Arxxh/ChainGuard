FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /build
COPY backend/pom.xml pom.xml
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp dependency:resolve
COPY backend/src src
COPY backend/docker/HealthCheck.java docker/HealthCheck.java
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -ntp package \
    && javac --release 21 -d /build/health docker/HealthCheck.java

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN groupadd --gid 10001 chainguard && useradd --uid 10001 --gid 10001 --no-create-home chainguard
COPY --from=build --chown=10001:10001 /build/target/chainguard-0.1.0.jar app.jar
COPY --from=build --chown=10001:10001 /build/target/otel/opentelemetry-javaagent.jar instrumentation/opentelemetry-javaagent.jar
COPY --from=build --chown=10001:10001 /build/health/HealthCheck.class HealthCheck.class
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=5s --start-period=40s --retries=6 CMD ["java", "-cp", "/app", "HealthCheck"]
ENTRYPOINT ["java", "-javaagent:/app/instrumentation/opentelemetry-javaagent.jar", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
