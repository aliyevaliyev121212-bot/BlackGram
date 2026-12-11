FROM gradle:8.9-jdk17 AS build
WORKDIR /workspace
COPY gradle gradle
COPY build.gradle.kts settings.gradle.kts gradle.properties ./
COPY server server
RUN gradle :server:installDist -PserverOnly --no-daemon --stacktrace

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /workspace/server/build/install/server /app
RUN mkdir -p /data/files /data/releases
EXPOSE 8080
ENTRYPOINT ["/app/bin/server"]
