FROM docker:cli AS docker-cli

FROM eclipse-temurin:25-jdk AS build
WORKDIR /build
COPY gradlew *.gradle.kts gradle.properties ./
COPY gradle gradle
COPY src src
# The cache keeps Gradle and all libraries between builds.
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon bootJar
# One image layer for the libraries and one for the app, so that updates stay small.
RUN java -Djarmode=tools -jar build/libs/app.jar extract --layers --destination layers
# SQLite would unpack its native library to /tmp at each start, but nothing in /tmp may be executed.
RUN jar xf build/libs/app.jar BOOT-INF/lib \
    && jar xf BOOT-INF/lib/sqlite-jdbc-*.jar "org/sqlite/native/Linux-Musl/$(uname -m)" \
    && mv "org/sqlite/native/Linux-Musl/$(uname -m)" sqlite

FROM eclipse-temurin:25-jre-alpine
COPY --from=docker-cli /usr/local/bin/docker /usr/local/bin/docker
# Saves and restores the database. Must not be older than the server in compose.yaml.
RUN apk add --no-cache postgresql18-client \
    && adduser -D -H -u 10001 lootpanel
WORKDIR /app
COPY --from=build /build/sqlite sqlite
COPY --from=build /build/layers/dependencies/ /build/layers/spring-boot-loader/ ./
COPY --from=build /build/layers/snapshot-dependencies/ /build/layers/application/ ./

USER lootpanel

# Docker only restarts what has ended. So this ends a backend that has not answered at all for five minutes.
HEALTHCHECK --interval=30s --timeout=10s --start-period=90s --start-interval=2s \
    CMD answer=$(wget -q -T 5 -O /dev/null http://127.0.0.1:8000/api/health 2>&1) && { rm -f /tmp/silent; exit 0; }; \
        case "$answer" in \
            *HTTP/*) rm -f /tmp/silent ;; \
            *) [ -e /tmp/silent ] || touch /tmp/silent; [ -z "$(find /tmp/silent -mmin +5)" ] || kill 1 ;; \
        esac; exit 1

# Memory settings for a small server, measured together: a quarter less than with the defaults of Java, which reserves
# most of the heap at once and optimizes for load that LootPanel does not have. Restarts instead of limping along
# without memory.
CMD ["java", "-Xms32m", "-Xmx256m", "-Xmn24m", "-XX:+UseSerialGC", "-XX:+UseCompactObjectHeaders", \
     "-XX:TieredStopAtLevel=1", "-XX:+ExitOnOutOfMemoryError", \
     "--enable-native-access=ALL-UNNAMED", "-Dorg.sqlite.lib.path=/app/sqlite", "-jar", "app.jar"]
