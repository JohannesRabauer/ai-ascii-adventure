# Builds and runs the game. Used by Docker/docker-compose.yml; build context is the project root.
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
# Fetch the dependencies in their own layer so a code change does not download them again.
RUN mvn -B -q -Pproduction dependency:go-offline
COPY src src
RUN mvn -B -q -Pproduction -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
# Saves and the optional art pack live outside the image, see the volumes in docker-compose.yml.
ENV VAADIN_LAUNCH_BROWSER=false
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
