# segmentation-service

Service Spring Boot 3 / Java 17 qui orchestre les tâches de segmentation : lecture de l'image par le client gRPC `exam-image-service`, appel multipart synchrone à `ai-inference`, conservation du PNG dans MinIO, persistance PostgreSQL et publication RabbitMQ.

## API

- `POST /api/v1/segmentations` — corps JSON `{ "examId": "UUID", "modele": "unet|unetpp|segformer" }`.
- `GET /api/v1/segmentations/{id}` — état et métriques de la tâche.
- `GET /api/v1/segmentations?examId={uuid}` — tâches d'un examen.
- `GET /api/v1/segmentations/{id}/mask` — masque PNG privé.
- `GET /actuator/health` et `GET /actuator/prometheus` — santé et métriques.

Les réponses de création transmettent `X-Correlation-Id` (une valeur entrante est conservée, sinon une valeur UUID est générée); la valeur est envoyée à ai-inference et ajoutée à l'événement `segmentation.terminee`.

## Événements

Exchange topic durable `medvision.events` : publication avec la routing key `segmentation.terminee`, consommation de `masque.valide` dans `segmentation.masque-valide.q`. Les messages invalides ou en échec sont routés vers `medvision.dlx` et `segmentation.masque-valide.dlq`. Le contrat `masque.valide` suit `microservices/docs/uml/seq_review.puml` et les exemples du dossier de conception.

## Exécution

Depuis `microservices/` avec le fichier `.env` local configuré :

```powershell
docker compose up -d --build segmentation-service
```

Pour les tests sans serveur gRPC exam-image-service, activer explicitement le profil local `fake-exam-image`. Il n'est pas activé dans la configuration standard.

Tests unitaires et génération du contrat gRPC :

```powershell
mvn -f microservices/pom.xml -pl segmentation-service -am test
```

Le service conserve une tâche `EN_COURS`, puis `TERMINEE` ou `ECHEC`. Dice est calculé sur les pixels grayscale > 127; deux masques vides donnent `1.0`.
