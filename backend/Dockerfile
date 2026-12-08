# ==============================================================================
# MyBooking Spring Boot Resource Server — Multi-Stage Production Dockerfile
# Pinned Multi-Arch Temurin 25 LTS (amd64 + arm64) | Non-Root User (CICD-010)
# Build context: repository root (docker build -f backend/Dockerfile .)
# ==============================================================================
FROM eclipse-temurin:25.0.5.1_2-jdk-noble AS builder

WORKDIR /workspace

COPY mvnw pom.xml ./
COPY .mvn .mvn
COPY backend/pom.xml backend/pom.xml
RUN chmod +x ./mvnw && ./mvnw -B -pl backend dependency:go-offline

COPY backend/src backend/src
RUN ./mvnw -B -pl backend -DskipTests package

FROM eclipse-temurin:25.0.5.1_2-jre-noble AS runtime

WORKDIR /app

RUN apt-get update \
  && apt-get upgrade -y --no-install-recommends \
  && rm -rf /var/lib/apt/lists/* \
  && groupadd --system appgroup && useradd --system --gid appgroup --no-create-home appuser

COPY --from=builder --chown=appuser:appgroup /workspace/backend/target/hotel-management-*.jar /app/app.jar

USER appuser

EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=5s --start-period=25s --retries=12 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8080 && printf 'GET /api/auth/me HTTP/1.1\\r\\nHost: localhost\\r\\nConnection: close\\r\\n\\r\\n' >&3 && head -n 1 <&3 | grep -qE 'HTTP/1\\.[01] (200|401)'"]

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
