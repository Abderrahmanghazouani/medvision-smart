# Supervision MedVision : Prometheus + Grafana + Zipkin

- **Prometheus** lit toutes les 15 s les métriques de chaque service : `/actuator/prometheus` pour les services
  Spring Boot, `/metrics` pour ai-inference (BNF-08). Configuration : `prometheus/prometheus.yml`.
- **Grafana** affiche le tableau de bord **« MedVision Smart : services »** (dossier MedVision), chargé tout seul
  au démarrage depuis `grafana/dashboards/medvision.json`, avec Prometheus déjà branché.
- **Zipkin** (bonus) montre le chemin et la durée de chaque requête (une « trace », repérée par un `traceId`).

## Lancer

1. Ajouter dans `microservices/.env` une ligne `GRAFANA_PASSWORD=...` (mot de passe du compte `admin` de Grafana).
2. Depuis `microservices/`, avec les services déjà lancés par `docker compose` :
   ```
   docker compose -f docker-compose.yml -f docker-compose.monitoring.yml up -d
   ```
   (sans nom de service, pour que exam-image-service et mask-review-service redémarrent avec le traçage allumé)
3. Ouvrir :
   - Grafana : http://localhost:3000 (admin / GRAFANA_PASSWORD) → le tableau de bord s'ouvre directement
   - Prometheus : http://localhost:9092 → menu **Status → Targets** : chaque service doit être **UP**
   - Zipkin : http://localhost:9411 → **Run Query** pour voir les dernières requêtes (aussi dans Grafana, menu **Explore → Zipkin**)

Le fichier `docker-compose.monitoring.yml` s'ajoute au compose principal sans le modifier. Il active aussi les
histogrammes de durée de segmentation-service (variable d'environnement), pour calculer sa latence p95.

Arrêter : `docker compose -f docker-compose.yml -f docker-compose.monitoring.yml stop prometheus grafana zipkin`

## Le tableau de bord

Filtre **Service** en haut (un, plusieurs ou tous). Panneaux :

| Panneau | Ce qu'il montre |
|---|---|
| Services en ligne | Prometheus arrive-t-il à lire le service (en ligne / arrêté) |
| Requêtes par seconde | requêtes HTTP reçues, hors `/actuator`, `/health` et `/metrics` |
| Latence p95 | 95 % des requêtes répondent en moins de ce temps |
| Erreurs 5xx par seconde, Part d'erreurs 5xx | réponses en erreur serveur, en nombre et en part du total |
| Mémoire JVM, CPU, threads, pauses GC | santé de chaque JVM (et mémoire / CPU du processus ai-inference) |

## À savoir

- Prometheus joint les services par leur nom dans le réseau Docker (`exam-image-service:8082`…). Un service lancé
  depuis l'IDE (`demarrer-dev.ps1`) tourne hors Docker : remplacer son adresse par `host.docker.internal:<port>`
  dans `prometheus/prometheus.yml`, puis `docker compose ... restart prometheus`.
- **auth-service et api-gateway** restent « arrêté » dans Grafana tant qu'ils n'exposent pas `/actuator/prometheus` :
  il leur faut la dépendance `micrometer-registry-prometheus`, `prometheus` dans
  `management.endpoints.web.exposure.include`, et pour auth-service une autorisation de `/actuator/prometheus`
  dans sa configuration de sécurité.
- La latence p95 a besoin des histogrammes (`management.metrics.distribution.percentiles-histogram.http.server.requests`) :
  ils sont activés dans exam-image-service et mask-review-service, et pour segmentation-service par le compose de supervision.

## Zipkin (traçage)

- exam-image-service et mask-review-service envoient leurs traces quand `TRACING_ENABLED=true` (mis par
  `docker-compose.monitoring.yml`, avec `ZIPKIN_URL=http://zipkin:9411/api/v2/spans`). Sans ce fichier, le traçage
  est coupé et rien ne change. Toutes les requêtes sont tracées (`TRACING_SAMPLING=1.0`, utile pour la démo).
- Les appels à `/actuator` (santé pour Consul, métriques pour Prometheus) ne sont pas envoyés à Zipkin (`TracageConfig`).
- Le `traceId` apparaît aussi dans chaque ligne de log, ce qui permet de retrouver les logs d'une requête.
- Pour suivre une requête de bout en bout (Gateway → service), api-gateway, auth-service et segmentation-service
  ont besoin des mêmes dépendances (`micrometer-tracing-bridge-brave`, `zipkin-reporter-brave`) et des mêmes réglages
  `management.tracing` / `management.zipkin` que dans l'`application.yml` d'exam-image-service.
- Zipkin garde les traces en mémoire : elles disparaissent quand on l'arrête.
