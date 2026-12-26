# 03 — Fiches descriptives des microservices

Livrable du sprint 1 : **fiche descriptive de chaque microservice** (tâche T1.5).
Chaque fiche suit le même modèle, imposé par la consigne « Tracer l'architecture microservices » :
nom et responsabilité, technologies, persistance, interfaces (API REST, événements émis et reçus).

| Fiche | Responsable | État |
|---|---|---|
| 1. exam-image-service | Hiba | À compléter |
| 2. segmentation-service | Anas | À compléter |
| 3. ai-inference | Abderrahman | Rédigée |
| 4. mask-review-service | Hiba | À compléter |
| 5. auth-service | Hiba | À compléter |

Règles communes :

- toutes les routes sont préfixées par `/api/v1/` et passent par l'API Gateway ;
- chaque service s'enregistre dans **Consul** et expose `/actuator/health` (ou `/health` pour ai-inference) ;
- chaque service expose ses métriques pour Prometheus (`/actuator/prometheus`, ou `/metrics` pour ai-inference) ;
- les noms des événements et des bases doivent rester identiques à ceux de `02_decoupage_domaines.md`.

---

## Modèle de fiche (à recopier pour chaque service)

### N. nom-du-service

**Responsabilité** : …

**Fonctionnalités principales** : …

**Technologies** : …

**Persistance** : base, données gérées, stockage objet éventuel.

**API REST exposées**

| Méthode | Endpoint | Rôle | Entrée | Sortie | Codes |
|---|---|---|---|---|---|

**Appels vers d'autres services** : …

**Événements** : émis / reçus.

**Résilience et observabilité** : …

**Besoins couverts** : …

---

## 1. exam-image-service

*À compléter par Hiba.*

## 2. segmentation-service

**Responsabilité** : orchestrer une tâche de segmentation, conserver le masque et calculer après revue le Dice IA / radiologue.

**Fonctionnalités principales** : récupération d'image via `ImageService/GetImage` gRPC, appel REST synchrone à ai-inference, persistance PostgreSQL, stockage MinIO, publication `segmentation.terminee`, consommation idempotente de `masque.valide`.

**Technologies** : Java 17, Spring Boot 3.3, Spring Data JPA, Flyway, gRPC client, Apache HttpClient 5 (REST multipart), Resilience4j, RabbitMQ, MinIO, Consul, Actuator/Micrometer Prometheus.

**Persistance** : `segmentation_db`, table `segmentation_task`; masques dans le bucket MinIO `masks`.

**API REST exposées**

| Méthode | Endpoint | Rôle | Entrée | Sortie | Codes |
|---|---|---|---|---|---|
| POST | `/api/v1/segmentations` | Lancer une segmentation | `{examId, modele}` | `{segmentationId, statut, latenceMs, surfacePx}` | 201, 400, 503 |
| GET | `/api/v1/segmentations/{id}` | Consulter une tâche | UUID | `{segmentationId, statut, latenceMs, surfacePx}` | 200, 404 |
| GET | `/api/v1/segmentations?examId={id}` | Lister par examen | UUID examen | liste de DTO de segmentation | 200 |
| GET | `/api/v1/segmentations/{id}/mask` | Récupérer le masque | UUID tâche | `image/png` | 200, 404 |

**Appels vers d'autres services** : gRPC vers exam-image-service; POST REST vers ai-inference avec timeout de 10 s, retry (3 tentatives max) et circuit breaker.

**Événements** : publie le JSON `segmentation.terminee` sur `medvision.events` avec `eventId`, `type`, `occurredAt`, `correlationId`, les identifiants, modèle, jeu de données, URL MinIO signée 24 h, dimensions et métriques; consomme `masque.valide` depuis `segmentation.masque-valide.q`.

**Résilience et observabilité** : statuts `EN_COURS`, `TERMINEE`, `ECHEC`; Consul, `/actuator/health`, `/actuator/prometheus`; `X-Correlation-Id` propagé à ai-inference et dans `segmentation.terminee`; file de quarantaine RabbitMQ `segmentation.masque-valide.dlq`.

**Besoins couverts** : BF-07 à BF-12, BF-17, BNF-04 à BNF-08.

## 3. ai-inference

**Responsabilité** : exécuter les modèles de deep learning entraînés dans la partie IA du projet et
renvoyer, pour une image donnée, un masque binaire de la lésion. Service purement technique et
**sans état** : il ne stocke aucune donnée métier et n'est appelé que par segmentation-service.

**Fonctionnalités principales**

- Charger au démarrage les modèles **U-Net**, **U-Net++** (imposés par le sujet) et **SegFormer**
  (meilleur modèle de notre étude : Dice test 0,781 sur BUSI et 0,916 sur Kvasir-SEG).
- Les modèles ayant été entraînés séparément par jeu de données, le service charge **un jeu de poids
  par couple (modèle, jeu de données)**, soit 6 fichiers : `{unet, unetpp, segformer} × {busi, kvasir}`.
- Prétraiter l'image exactement comme à l'entraînement : conversion en RVB 3 canaux (une image en
  niveaux de gris est recopiée sur les 3 canaux), redimensionnement en 256 × 256 (interpolation
  INTER_AREA), normalisation ImageNet.
- Prédire, appliquer la sigmoïde puis le seuil de 0,5, et remettre le masque à la taille d'origine
  de l'image (interpolation au plus proche voisin).
- Mesurer et renvoyer la latence d'inférence ainsi que la surface du masque (en pixels).

**Technologies**

| Rôle | Choix |
|---|---|
| Langage et API | Python 3.11, FastAPI, Uvicorn |
| Deep learning | PyTorch et segmentation_models_pytorch pour U-Net (ResNet-34), U-Net++ (ResNet-34) et SegFormer (MiT-B2) ; aucun usage de transformers |
| Traitement d'image | OpenCV, NumPy |
| Découverte de services | Enregistrement dans Consul au démarrage (API HTTP de Consul) |
| Métriques | prometheus-fastapi-instrumentator (endpoint `/metrics`) |
| Documentation | OpenAPI générée automatiquement par FastAPI (`/docs`) |
| Conteneur | Image Docker `python:3.11-slim`, PyTorch version CPU (GPU possible si disponible) |

**Persistance** : aucune base de données. Les fichiers de poids (format PyTorch, demi-précision fp16,
publiés dans la Release GitHub `v2-modeles`) sont montés en lecture seule dans le conteneur
(`/models`) et convertis en précision normale au chargement.

Les architectures sont instanciees avec `creer_modele(nom, pretrained=False)` depuis `models.py`. Le PNG conserve les dimensions originales et contient des pixels `0` ou `255` ; `surface_px` compte les pixels positifs du masque binaire interne.

**API REST exposées**

| Méthode | Endpoint | Rôle | Entrée | Sortie | Codes |
|---|---|---|---|---|---|
| POST | `/api/v1/predict` | Segmenter une image | `multipart/form-data` : `image` (PNG/JPEG), `modele` (`unet`, `unetpp`, `segformer`), `dataset` (`busi`, `kvasir`) | JSON : `modele`, `dataset`, `masque_png` (base64), `largeur`, `hauteur`, `surface_px`, `latence_ms` | 200, 400 (parametres, format ou image invalide), 404 (modele inconnu), 413 (fichier trop volumineux), 503 (modele ou inference indisponible) |
| GET | `/api/v1/models` | Lister les modeles charges | - | JSON : `{"modeles": [{"modele": "unet", "dataset": "busi"}, ...]}` | 200 |
| GET | `/health` | Vérification de santé (Consul) | — | `{"status": "UP", "modeles_charges": 6}` | 200, 503 |
| GET | `/metrics` | Métriques Prometheus | — | Format texte Prometheus | 200 |

Exemple de réponse de `POST /api/v1/predict` :

```json
{
  "modele": "segformer",
  "dataset": "busi",
  "largeur": 562,
  "hauteur": 471,
  "surface_px": 18342,
  "latence_ms": 41.7,
  "masque_png": "iVBORw0KGgoAAAANSUhEUgAA..."
}
```

**Appels vers d'autres services** : aucun appel métier. Le service s'enregistre seulement auprès de
Consul (nom logique `ai-inference`, check HTTP sur `/health` toutes les 10 s).

**Événements** : aucun. Le choix est volontaire : l'inférence est rapide (environ 30 ms sur GPU,
moins de 2 s sur CPU, BNF-03) et segmentation-service a besoin du résultat immédiatement ; un appel
REST synchrone suffit, une file de messages serait artificielle.

**Résilience et observabilité**

- Le service peut être répliqué (plusieurs instances enregistrées dans Consul), car il est sans état.
- Côté appelant, segmentation-service protège l'appel par Resilience4j (timeout de 10 s, 2 nouvelles
  tentatives, circuit breaker) ; en cas d'indisponibilité, la tâche passe au statut « échec » sans
  bloquer le reste de la plateforme (BNF-04).
- Métriques exposées : nombre de requêtes, latence (p50, p95) et taux d'erreur par modèle.
- Un identifiant de corrélation transmis dans l'en-tête `X-Correlation-Id` est repris dans les logs.

**Besoins couverts** : BF-07, BF-09, BF-22, BNF-03, BNF-08, BNF-09, BNF-11.

## 4. mask-review-service

*À compléter par Hiba.*

## 5. auth-service

*À compléter par Hiba.*
