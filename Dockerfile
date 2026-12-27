# Builds the app into a small image for the server (the workflows build it for Intel/AMD, x86-64).
# Tests are not run here: the GitHub Actions workflow runs them before building the image.

# The exact images (Java 21 on Ubuntu). Dependabot offers newer ones once a month, so Java and the system stay up to date
# also when nothing else changes.
FROM eclipse-temurin:21-jdk@sha256:a23dfdaf46f0fed2a5332565fe504fc02cfe0149ca68f6a58722ab96020cf68d AS build
WORKDIR /workspace
COPY mvnw pom.xml ./
COPY .mvn .mvn
# Store the build tools and libraries by building an empty program. This layer is reused until pom.xml changes.
# Maven Central sometimes refuses GitHub's machines (429 Too Many Requests); then use Google's copy of it.
RUN mkdir -p src/main/java \
    && echo 'class Warmup { public static void main(String[] args) { } }' > src/main/java/Warmup.java \
    && { ./mvnw -B -q -DskipTests package \
         || { echo "Trying Google's copy of Maven Central"; \
              .mvn/use-mirror.sh && ./mvnw -B -q -DskipTests package; }; } \
    && rm -rf src target
COPY src src
# Offline: everything is stored above, so a change to the code downloads nothing.
# The app is then unpacked: its libraries as files next to it (unpacked/lib), not inside one big file. The app looks for
# files such as styles many times for each page, and inside the big file every look is slow.
RUN ./mvnw -B -q -o -DskipTests package && cp target/*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --destination unpacked

FROM eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app app
# Pictures live here, on a Docker volume (see deploy/docker-compose.yml); the app user must be able to write.
RUN mkdir -p /data/media && chown app:app /data/media
# The libraries first: they change only with pom.xml, so most new versions send the server only the small app.jar.
COPY --from=build /workspace/unpacked/lib lib
COPY --from=build /workspace/unpacked/app.jar app.jar
USER app
EXPOSE 8080
# Use most of the container's memory limit for the Java heap. If memory still runs out, exit
# instead of limping on, so Docker restarts the app (restart: unless-stopped).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
