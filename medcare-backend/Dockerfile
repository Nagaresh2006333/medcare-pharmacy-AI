# Build stage (Maven 3.9 + Eclipse Temurin JDK 25)
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app

COPY pom.xml .
RUN mvn dependency:go-offline -B || true

COPY src src
RUN mvn package -DskipTests -B

# Runtime stage (Eclipse Temurin JRE 25)
FROM eclipse-temurin:25-jre
WORKDIR /app

COPY --from=build /app/target/*.jar app.jar
COPY uploads ./uploads
RUN mkdir -p /app/uploads-private/prescriptions

ENV PORT=8080
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
