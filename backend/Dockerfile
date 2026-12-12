# Build with a full JDK, run on a small JRE: ~200 MB instead of ~800 MB.
# Versions are pinned — never :latest, which changes under you and breaks a
# deploy for no visible reason.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Dependencies first, so a code change does not re-download the world.
COPY pom.xml .
RUN mvn -B dependency:go-offline

COPY src ./src
RUN mvn -B clean package -DskipTests


FROM eclipse-temurin:21.0.5_11-jre-alpine AS runtime
WORKDIR /app

# Never run as root.
RUN addgroup -S app && adduser -S app -G app

COPY --from=build /build/target/*.jar app.jar
RUN chown -R app:app /app
USER app

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
    CMD wget -qO- http://localhost:8080/actuator/health/liveness || exit 1

ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
