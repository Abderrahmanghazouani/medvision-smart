FROM maven:3.9.9-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY microservices ./microservices
RUN mvn -f microservices/pom.xml -pl segmentation-service -am -DskipTests package
FROM eclipse-temurin:17-jre
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /workspace/microservices/segmentation-service/target/segmentation-service-*.jar app.jar
EXPOSE 8083
# Le service ne tourne pas en root (Sonar docker:S6471)
RUN useradd --create-home --uid 1001 appuser
USER appuser
ENTRYPOINT ["java","-jar","/app/app.jar"]
