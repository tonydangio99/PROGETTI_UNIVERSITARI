# PICUS application image (ADR-033). Build: docker build -t picus .
# Build stage: package the jar with the same Maven/JDK the team uses (Java 21).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# Runtime stage: only the JRE and the jar, run as an unprivileged user.
FROM eclipse-temurin:21-jre
RUN useradd --system --no-create-home picus
WORKDIR /app
COPY --from=build /src/target/picus-*.jar picus.jar
USER picus
EXPOSE 8080
ENV SPRING_PROFILES_ACTIVE=prod
ENTRYPOINT ["java", "-jar", "/app/picus.jar"]
