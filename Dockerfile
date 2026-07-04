FROM maven:3.9.6-eclipse-temurin-17 AS builder
WORKDIR /app
COPY pom.xml .
COPY src ./src
RUN mvn clean package -DskipTests

FROM eclipse-temurin:17-jre-jammy
WORKDIR /app
# Create group 1000 first, then create the user and add them to it
RUN groupadd -g 1000 render-secrets && useradd -m -u 1001 -G render-secrets appuser
COPY --from=builder /app/target/*.jar app.jar
USER appuser
EXPOSE 8080
# Update this line at the bottom of your Dockerfile
ENTRYPOINT ["java", "-Xmx300m", "-Xms150m", "-XX:+UseSerialGC", "-jar", "app.jar"]
