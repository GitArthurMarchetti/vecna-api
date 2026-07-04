# Stage 1: build
FROM maven:3.9-eclipse-temurin-17-alpine AS build
WORKDIR /app
COPY pom.xml .
# Adicionado o cache do Maven para não baixar tudo do zero a cada mudança no pom.xml
RUN --mount=type=cache,target=/root/.m2 mvn dependency:go-offline -q
COPY src ./src
# Adicionado o cache do Maven aqui também
RUN --mount=type=cache,target=/root/.m2 mvn package -DskipTests -q

# Stage 2: run
# ONNX Runtime requires glibc; Alpine (musl) is incompatible
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
COPY --from=build /app/target/vecna-0.0.1-SNAPSHOT.jar app.jar
ENTRYPOINT ["java", \
  "-Djava.net.preferIPv4Stack=true", \
  "-XX:+UseSerialGC", \
  "-XX:TieredStopAtLevel=1", \
  "-XX:MaxRAMPercentage=70", \
  "-XX:MaxMetaspaceSize=128m", \
  "-Xss512k", \
  "-jar", "app.jar"]
