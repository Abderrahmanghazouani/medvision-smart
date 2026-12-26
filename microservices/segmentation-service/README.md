# segmentation-service

Service Spring Boot 3 / Java 17 qui orchestre les tâches de segmentation : lecture de l'image par le client gRPC `exam-image-service`, appel multipart synchrone à `ai-inference`, conservation du PNG dans MinIO, persistance PostgreSQL et publication RabbitMQ.

## API

- `POST /api/v1/segmentations` — corps JSON `{ "examId": "UUID", "modele": "unet|unetpp|segformer" }`.
- `GET /api/v1/segmentations/{id}` — état et métriques de la tâche.
- `GET /api/v1/segmentations?examId={uuid}` — tâches d'un examen.
- `GET /api/v1/segmentations/{id}/mask` — masque PNG privé.
- `GET /api/v1/segmentations/stats` — agrégats globaux, via la route Gateway existante `/api/v1/segmentations/**`.
- `GET /actuator/health` et `GET /actuator/prometheus` — santé et métriques.

Les réponses de création transmettent `X-Correlation-Id` (une valeur entrante est conservée, sinon une valeur UUID est générée); la valeur est envoyée à ai-inference et ajoutée à l'événement `segmentation.terminee`.

La création, la consultation et chaque entrée de l'historique ont le même format.
La date est en UTC ISO 8601. Le Dice reste nul avant revue et le jeu peut être
nul avant la réponse gRPC. Une création en échec HTTP 503 ajoute `error`.

```json
{"segmentationId":"776bbf7a-ff16-419c-be8c-6e1177d1cab0","statut":"TERMINEE","latenceMs":300.2,"surfacePx":253,"modele":"unetpp","jeuDonnees":"BUSI","diceScore":null,"dateCreation":"2026-12-26T20:16:42.660018Z"}
```

Pour le tableau de bord, `nb` compte toutes les tâches, y compris les échecs.
Chaque moyenne de latence porte sur les tâches `TERMINEE` du modèle avec une
latence renseignée, en millisecondes. Un modèle sans mesure est absent.
La moyenne du Dice ignore les scores nuls au sens SQL et conserve les zéros.
Sur une base vide, le service renvoie HTTP 200 avec le corps suivant.

```json
{"nb":0,"latenceMoyenneParModeleMs":{},"diceIaHumainMoyen":null}
```

## Événements

Le serveur gRPC envoie `KVASIR_SEG` ou `BUSI`. Les valeurs internes et celles
envoyées à FastAPI sont `kvasir` et `busi`. REST et `segmentation.terminee`
exposent `KVASIR` et `BUSI`. Le modèle est en minuscules en REST et en
majuscules dans l'événement.

Les trois services déclarent `medvision.dlx` en **direct**. Si un ancien
vhost contient déjà cet exchange en topic, RabbitMQ refuse la déclaration
(406). Utiliser un vhost neuf avec les permissions du compte applicatif et
la même variable `SPRING_RABBITMQ_VIRTUAL_HOST` dans les trois services
Spring. Conserver les files existantes pour une migration coordonnée.

Exchange topic durable `medvision.events` : publication avec la routing key `segmentation.terminee`, consommation de `masque.valide` dans `segmentation.masque-valide.q`. Les messages invalides ou en échec sont routés vers `medvision.dlx` et `segmentation.masque-valide.dlq`. Le contrat `masque.valide` suit `microservices/docs/uml/seq_review.puml` et les exemples du dossier de conception.

## Exécution

Depuis `microservices/` avec le fichier `.env` local configuré :

```powershell
docker compose config -q
docker compose up -d --build exam-image-service ai-inference segmentation-service
```

Pour les tests sans serveur gRPC exam-image-service, activer explicitement le profil local `fake-exam-image`. Il n'est pas activé dans la configuration standard.

Le client réel appelle `ImageService/GetImage` sur `static://localhost:9090`
sous Windows et `static://exam-image-service:9090` dans Compose
(`EXAM_GRPC_ADDRESS`). L'API écoute sur 8083.

### Variante Windows avec Python 3.12 et Java locaux

Depuis `microservices/`, avec les six fichiers
`{busi,kvasir}_{unet,unetpp,segformer}_graine0_fp16.pth` dans
`poids_v2_fp16/` à la racine du dépôt. Libérer les ports 8000 et 8083 si
les deux services tournent déjà sous Docker. Garder le venv hors du dépôt.

```powershell
docker compose up -d postgres rabbitmq minio consul exam-image-service
Set-Location ai-inference
$venv = Join-Path $env:LOCALAPPDATA 'MedVision\venv312'
py -3.12 -m venv $venv
$python = Join-Path $venv 'Scripts\python.exe'
& $python -m pip install -r requirements.txt
$env:MODEL_DIR = '../../poids_v2_fp16'
$env:CONSUL_ADDRESS = 'host.docker.internal'
$env:SERVICE_URL = 'http://host.docker.internal:8000'
& $python -m uvicorn app.main:app --host 0.0.0.0 --port 8000
```

Cette écoute permet à Consul sous Docker de joindre Windows. Sur un réseau
non fiable, limiter l'accès dans le pare-feu. Pour un test isolé, garder
l'écoute par défaut sur 127.0.0.1. Dans un second terminal depuis `microservices/`,
reprendre la configuration locale de Compose sans afficher les mots de passe.

```powershell
Invoke-RestMethod http://localhost:8000/health
Invoke-RestMethod http://localhost:8000/api/v1/models
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$cfg = (docker compose config --format json | ConvertFrom-Json).services.'segmentation-service'.environment
foreach ($key in 'DB_USER','DB_PASSWORD','RABBITMQ_USER','RABBITMQ_PASSWORD','MINIO_USER','MINIO_PASSWORD') {
    Set-Item "Env:$key" $cfg.$key
}
$env:SPRING_CLOUD_CONSUL_DISCOVERY_PREFER_IP_ADDRESS = 'false'
$env:SPRING_CLOUD_CONSUL_DISCOVERY_HOSTNAME = 'host.docker.internal'
mvn -pl segmentation-service -am package
& "$env:JAVA_HOME\bin\java.exe" -jar segmentation-service/target/segmentation-service-0.1.0-SNAPSHOT.jar
```

Tests unitaires et génération du contrat gRPC depuis la racine du dépôt

```powershell
mvn -f microservices/pom.xml -pl segmentation-service -am test
```

Le service conserve une tâche `EN_COURS`, puis `TERMINEE` ou `ECHEC`. Dice est calculé sur les pixels grayscale > 127; deux masques vides donnent `1.0`.
