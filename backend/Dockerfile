# syntax=docker/dockerfile:1.7
# ---- build ----
FROM maven:3.9-eclipse-temurin-21 AS build
# Optional Maven Central mirror (e.g. https://maven-central.storage-download.googleapis.com/maven2)
ARG MAVEN_MIRROR_URL=""
WORKDIR /src
# Build context = repository root (backend sources + seed data sets)
COPY backend/ backend/
COPY seed/ seed/
WORKDIR /src/backend
# Optional corporate/proxy CA certificate (PEM) passed as build secret "extra_ca".
RUN --mount=type=cache,target=/root/.m2 \
    --mount=type=secret,id=extra_ca,required=false \
    if [ -s /run/secrets/extra_ca ]; then \
      mkdir -p /tmp/ca && \
      awk '/BEGIN CERT/{n++} n{print > ("/tmp/ca/cert" n ".pem")}' /run/secrets/extra_ca && \
      for f in /tmp/ca/cert*.pem; do \
        keytool -importcert -noprompt -cacerts -storepass changeit -alias "extra-${f##*/}" -file "$f" >/dev/null 2>&1 || true; \
      done; \
    fi && \
    if [ -n "$MAVEN_MIRROR_URL" ]; then \
      printf '<settings><mirrors><mirror><id>mirror</id><mirrorOf>central</mirrorOf><url>%s</url></mirror></mirrors></settings>' "$MAVEN_MIRROR_URL" > /tmp/settings.xml; \
    else echo '<settings/>' > /tmp/settings.xml; fi && \
    mvn -B -s /tmp/settings.xml -Dquick -DskipTests package && \
    java -Djarmode=tools -jar app/target/dd-erp.jar extract --layers --launcher --destination /extracted

# ---- runtime ----
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S -g 10001 erp && adduser -S -u 10001 erp -G erp
WORKDIR /app
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER 10001
EXPOSE 8080
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError" \
    TZ=UTC
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=10 \
  CMD wget -qO- http://127.0.0.1:8080/actuator/health/readiness || exit 1
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
