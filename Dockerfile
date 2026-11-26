FROM maven:3.9.11-eclipse-temurin-25 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -B dependency:go-offline
COPY src ./src
RUN mvn -B verify

FROM eclipse-temurin:25-jre-jammy
RUN groupadd --system gym && useradd --system --gid gym --home-dir /app gym
WORKDIR /app
COPY --from=build --chown=gym:gym /build/target/imperio-gym-1.0.0.jar app.jar
USER gym
ENV TZ=America/Lima
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=65", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
