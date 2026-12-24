# ---- Build stage ----
FROM gradle:8.4.0-jdk17 AS build
WORKDIR /app
COPY . .
RUN gradle bootJar -x test --no-daemon

# ---- Run stage ----
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar

# Render injects PORT; application.yml falls back to 8090 locally.
ENV PORT=8090
EXPOSE 8090

# Sized for Render's 512 MB free instance. SerialGC and a single JIT tier keep both the memory
# overhead and the cold-start time down — the service is spun down after 15 minutes idle, so
# startup speed matters more here than peak throughput.
ENV JAVA_OPTS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k"

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
