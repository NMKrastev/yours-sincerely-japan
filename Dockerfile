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
         || { echo "Trying Google's copy of Maven Central"; \
              .mvn/use-mirror.sh && ./mvnw -B -q -DskipTests package; }; } \
    && rm -rf src target
COPY src src
# Offline: everything is stored above, so a change to the code downloads nothing.
# The app is then unpacked: its libraries as files next to it (unpacked/lib), not inside one big file. The app looks for
# files such as styles many times for each page, and inside the big file every look is slow.
RUN ./mvnw -B -q -o -DskipTests package && cp target/*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --destination unpacked

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN groupadd --system app && useradd --system --gid app app
# Pictures live here, on a Docker volume (see deploy/docker-compose.yml); the app user must be able to write.
RUN mkdir -p /data/media && chown app:app /data/media
# The libraries first: they change only with pom.xml, so most new versions send the server only app.jar and app.jsa (below).
COPY --from=build /workspace/unpacked/lib lib
COPY --from=build /workspace/unpacked/app.jar app.jar
EXPOSE 8080
# Use most of the container's memory limit for the Java heap. If memory still runs out, exit
# instead of limping on, so Docker restarts the app (restart: unless-stopped).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
# Start the app once here, up to where it would open its door, and keep what Java learned about its classes (app.jsa). Each
# start on the server then reads that instead of doing the same work again. It needs no database and no real settings:
# every value below is made up. If the file ever doesn't fit the app, Java starts the slower way by itself.
RUN DB_DEFAULT_ADMIN=x DB_DEFAULT_ADMIN_PASS=x RECAPTCHA_SITE_KEY=x RECAPTCHA_SECRET_KEY=x APIKEY=x EMAIL_HOST=localhost \
    EMAIL_PORT=25 EMAIL_USERNAME=x@example.com EMAIL_PASSWORD=x ADMIN_FULL_NAME=x ADMIN_EMAIL=x@example.com ADMIN_PASSWORD=x \
    MEDIA_DIR=/tmp/media \
    timeout 180 java -XX:ArchiveClassesAtExit=app.jsa -Dspring.context.exit=onRefresh -jar app.jar \
        --spring.flyway.enabled=false --spring.jpa.hibernate.ddl-auto=none \
        --spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false \
        --spring.jpa.database-platform=org.hibernate.dialect.MySQLDialect \
    && test -s app.jsa && rm -rf /tmp/*
USER app
ENTRYPOINT ["java", "-XX:SharedArchiveFile=/app/app.jsa", "-jar", "/app/app.jar"]
