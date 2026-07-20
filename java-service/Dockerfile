FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
RUN mvn -B -DskipTests dependency:go-offline
COPY src ./src
RUN mvn -B package

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S finagent && adduser -S finagent -G finagent
RUN mkdir -p /app/storage/files && chown -R finagent:finagent /app
COPY --from=build /workspace/target/finagent-java-service-*.jar app.jar
USER finagent
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
