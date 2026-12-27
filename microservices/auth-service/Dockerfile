# auth-service : image Docker en deux étapes
# À construire depuis le dossier microservices/ (il faut le pom parent et medvision-proto) :
#   docker build -f auth-service/Dockerfile -t medvision/auth-service .
# ou simplement : docker compose up -d --build auth-service

# ---------- Étape 1 : compiler le .jar avec Maven ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY . .
# Le cache garde les dépendances Maven entre deux builds (pas de nouveau téléchargement).
# -am : construit aussi medvision-proto (le contrat gRPC) dont le service a besoin.
RUN --mount=type=cache,target=/root/.m2 \
    mvn -B -q -pl auth-service -am package -DskipTests

# ---------- Étape 2 : image finale, avec seulement Java et le .jar ----------
FROM eclipse-temurin:17-jre
WORKDIR /app
# Pas de root dans le conteneur
RUN useradd --system --uid 1001 medvision
COPY --from=build /src/auth-service/target/auth-service-*.jar app.jar
USER medvision
# 8081 = API REST (login, refresh, JWKS, gestion des comptes)
EXPOSE 8081
ENV JAVA_OPTS="-XX:MaxRAMPercentage=75"
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
