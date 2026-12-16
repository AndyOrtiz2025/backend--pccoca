# syntax=docker/dockerfile:1
# Imagen del backend para producción. La arma GitHub (workflow "Imagen Docker") al llegar algo a main;
# el servidor solo la descarga. También se puede armar a mano: docker build -t pccoca-backend .

# ─── 1. Compilar (las pruebas ya corrieron en el CI) ───
FROM eclipse-temurin:21-jdk-noble AS compilar
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
COPY src src
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q -DskipTests package \
	&& cp target/backend-*.jar /src/app.jar

# ─── 2. Imagen final: solo Java y el .jar, con un usuario sin permisos de administrador ───
FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S pccoca && adduser -S -G pccoca pccoca \
	&& mkdir -p /app/data/media && chown -R pccoca:pccoca /app
WORKDIR /app
COPY --from=compilar /src/app.jar app.jar
USER pccoca
ENV SPRING_PROFILES_ACTIVE=prod \
	MEDIA_STORAGE_PATH=/app/data/media \
	JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=5s --start-period=120s --retries=3 \
	CMD wget -qO- http://127.0.0.1:8080/actuator/health | grep -q '"UP"' || exit 1
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
