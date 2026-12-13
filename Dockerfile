# Builds the app into a small image for the server (the workflows build it for Intel/AMD, x86-64).
# Tests are not run here: the GitHub Actions workflow runs them before building the image.

FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
RUN ./mvnw -B -q dependency:go-offline
# go-offline misses the code generators (Lombok, MapStruct), so build an empty program once to store those too.
# These layers are reused until pom.xml changes. Maven Central sometimes refuses with "429 Too Many Requests": wait, try again.
RUN mkdir -p src/main/java \
    && echo 'class Warmup { public static void main(String[] args) { } }' > src/main/java/Warmup.java \
    && for wait in 30 60 120 240 0; do \
         ./mvnw -B -q -DskipTests package && break; \
         [ "$wait" = 0 ] && exit 1; \
         echo "Trying again in $wait seconds"; sleep "$wait"; \
       done \
    && rm -rf src target
COPY src src
# Offline: everything is stored above, so a change to the code downloads nothing.
RUN ./mvnw -B -q -o -DskipTests package && cp target/*.jar app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app app
# Pictures live here, on a Docker volume (see deploy/docker-compose.yml); the app user must be able to write.
RUN mkdir -p /data/media && chown app:app /data/media
COPY --from=build /workspace/app.jar app.jar
USER app
EXPOSE 8080
# Use most of the container's memory limit for the Java heap. If memory still runs out, exit
# instead of limping on, so Docker restarts the app (restart: unless-stopped).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
