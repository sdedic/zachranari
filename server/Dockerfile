FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn --batch-mode package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S firefighters && adduser -S firefighters -G firefighters
WORKDIR /app
RUN mkdir /app/data && chown firefighters:firefighters /app/data
COPY --from=build --chown=firefighters:firefighters /workspace/target/firefighters-server.jar app.jar
USER firefighters
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
