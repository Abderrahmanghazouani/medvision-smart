# mask-review-service : image Docker en deux étapes
# À construire depuis le dossier microservices/ (il faut le pom parent) :
#   docker build -f mask-review-service/Dockerfile -t medvision/mask-review-service .
# ou simplement : docker compose up -d --build mask-review-service

# ---------- Étape 1 : compiler le .jar avec Maven ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY . .
# Le cache garde les dépendances Maven entre deux builds (pas de nouveau téléchargement).
# -am : construit aussi le pom parent dont le service hérite.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl mask-review-service -am package -DskipTests

# ---------- Étape 2 : image finale, avec seulement Java et le .jar ----------
FROM eclipse-temurin:17-jre
WORKDIR /app
# Pas de root dans le conteneur
RUN useradd --system --uid 1001 medvision
COPY --from=build /src/mask-review-service/target/mask-review-service-*.jar app.jar
USER medvision
# 8084 = API REST
EXPOSE 8084
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
