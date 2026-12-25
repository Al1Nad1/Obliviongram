# ==============================================================================
# Stage 1: Build Obliviongram Shared + Server with Maven (Layer-Cached)
# ==============================================================================
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder

WORKDIR /workspace

# Copy POM manifests first so dependency downloads are cached across code edits
COPY pom.xml ./
COPY obliviongram-shared/pom.xml obliviongram-shared/
COPY obliviongram-server/pom.xml obliviongram-server/
COPY obliviongram-client/pom.xml obliviongram-client/

RUN mvn -B -pl obliviongram-shared,obliviongram-server dependency:go-offline

# Copy only modules needed by the server container
COPY obliviongram-shared/src obliviongram-shared/src
COPY obliviongram-server/src obliviongram-server/src

RUN mvn -B -pl obliviongram-shared,obliviongram-server -am package -DskipTests

# ==============================================================================
# Stage 2: Minimal Hardened Runtime Image (Non-Root JRE 21 Alpine)
# ==============================================================================
FROM eclipse-temurin:21-jre-alpine AS runtime

LABEL org.opencontainers.image.title="Obliviongram Server" \
      org.opencontainers.image.description="Multithreaded TCP NDJSON messaging server backed by PostgreSQL" \
      org.opencontainers.image.source="https://github.com/Al1Nad1/Obliviongram"

# Create dedicated unprivileged system user and media storage volume directory
RUN addgroup -S obliviongram && adduser -S -G obliviongram obliviongram \
    && mkdir -p /app/libs /app/storage/media \
    && chown -R obliviongram:obliviongram /app

WORKDIR /app

# Separate dependency layer from application JAR for fast incremental image pulls
COPY --from=builder --chown=obliviongram:obliviongram /workspace/obliviongram-server/target/libs/ /app/libs/
COPY --from=builder --chown=obliviongram:obliviongram /workspace/obliviongram-server/target/obliviongram-server-*.jar /app/obliviongram-server.jar

USER obliviongram

ENV OBLIVIONGRAM_PORT=9090 \
    OBLIVIONGRAM_DB_URL=jdbc:postgresql://postgres:5432/obliviongram \
    OBLIVIONGRAM_DB_USER=obliviongram \
    OBLIVIONGRAM_DB_PASSWORD=obliviongram_dev \
    OBLIVIONGRAM_STORAGE_DIR=/app/storage/media \
    JAVA_OPTS="-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0"

EXPOSE 9090
VOLUME ["/app/storage/media"]

HEALTHCHECK --interval=15s --timeout=5s --start-period=15s --retries=4 \
    CMD nc -z 127.0.0.1 "${OBLIVIONGRAM_PORT}" || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -cp '/app/obliviongram-server.jar:/app/libs/*' com.obliviongram.server.ServerMain"]
