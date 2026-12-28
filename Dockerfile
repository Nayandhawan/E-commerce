# ─── Stage 0: Angular front end ─────────────────────────────────────────────
FROM node:20-alpine AS ui
WORKDIR /ui
COPY EcomUI/package.json EcomUI/package-lock.json ./
RUN npm ci
COPY EcomUI ./
RUN npm run build -- --configuration production --output-path /ui-dist

# ─── Stage 1: Build ──────────────────────────────────────────────────────────
FROM eclipse-temurin:17-jdk-alpine AS builder
WORKDIR /app

COPY mvnw pom.xml ./
COPY .mvn .mvn
# Download dependencies first (cached layer if pom.xml unchanged)
RUN ./mvnw dependency:go-offline -q

COPY src ./src
RUN rm -rf src/main/resources/static
COPY --from=ui /ui-dist src/main/resources/static
RUN ./mvnw package -DskipTests -q

# ─── Stage 2: Runtime ────────────────────────────────────────────────────────
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S appgroup && adduser -S appuser -G appgroup
RUN mkdir uploads && chown appuser:appgroup uploads
USER appuser

COPY --from=builder /app/target/shopkart.jar app.jar

ENV UPLOAD_DIR=/app/uploads JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=70

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
