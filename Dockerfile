# syntax=docker/dockerfile:1
# Image unique Bankroll : Angular construit puis embarqué dans le jar Spring Boot (SPEC §2).
# Contexte de build = racine du dépôt (voir .dockerignore : secrets/ et .env n'y entrent jamais).

# 1. Frontend Angular
FROM node:24.21-alpine AS frontend
WORKDIR /build
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npx ng build --configuration production

# 2. Backend Spring Boot (les tests tournent hors Docker : Testcontainers a besoin du socket Docker)
FROM maven:3.9.12-eclipse-temurin-25 AS backend
WORKDIR /build
COPY backend/pom.xml ./
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -q dependency:go-offline
COPY backend/src ./src
COPY --from=frontend /build/dist/frontend/browser/ ./src/main/resources/static/
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -DskipTests package

# 3. Exécution
FROM eclipse-temurin:25-jre
# tesseract-ocr + fra : lecture locale des captures (SPEC §13)
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl tesseract-ocr tesseract-ocr-fra \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system bankroll \
    && useradd --system --gid bankroll --no-create-home --shell /usr/sbin/nologin bankroll
WORKDIR /app
COPY --from=backend /build/target/bankroll.jar /app/app.jar
USER bankroll
ENV TZ=Europe/Paris
EXPOSE 8080
ENTRYPOINT ["java", \
    "-XX:MaxRAMPercentage=60", "-XX:MaxMetaspaceSize=160m", "-XX:ReservedCodeCacheSize=64m", \
    "-XX:+UseSerialGC", "-XX:+ExitOnOutOfMemoryError", \
    "-Duser.timezone=Europe/Paris", \
    "-jar", "/app/app.jar"]
