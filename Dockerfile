FROM maven:3.9.6-eclipse-temurin-17 AS builder
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
RUN groupadd -g 1000 render-secrets && useradd -m -u 1001 -G render-secrets appuser

RUN mkdir -p /app/certs
# Updated to match the exact "kafa-certs" folder name
COPY --from=builder /app/src/main/resources/kafa-certs/ca.pem /app/certs/ca.pem
COPY --from=builder /app/src/main/resources/kafa-certs/service.cert /app/certs/service.cert
COPY --from=builder /app/src/main/resources/kafa-certs/service.key /app/certs/service.key
RUN cat /app/certs/service.cert /app/certs/service.key > /app/certs/keystore.pem

COPY --from=builder /app/target/*.jar app.jar
USER appuser
EXPOSE 8080
ENTRYPOINT ["java", "-Xmx300m", "-Xms150m", "-XX:+UseSerialGC", "-jar", "app.jar"]
