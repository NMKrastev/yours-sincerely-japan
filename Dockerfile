# Builds the app into a small image for the server (the workflows build it for Intel/AMD, x86-64).
# Tests are not run here: the GitHub Actions workflow runs them before building the image.

FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
# Store the build tools and libraries by building an empty program. This layer is reused until pom.xml changes.
# Maven Central sometimes refuses GitHub's machines (429 Too Many Requests); then use Google's copy of it.
RUN mkdir -p src/main/java \
    && echo 'class Warmup { public static void main(String[] args) { } }' > src/main/java/Warmup.java \
    && { ./mvnw -B -q -DskipTests package \
         || { echo "Trying Google's copy of Maven Central"; rm -f .mvn/wrapper/maven-wrapper.jar; \
              MVNW_REPOURL=https://maven-central.storage-download.googleapis.com/maven2 \
              ./mvnw -B -q -s .mvn/mirror.xml -DskipTests package; }; } \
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
