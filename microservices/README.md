# MedVision Smart — Partie microservices

Plateforme de segmentation de lésions (BUSI, Kvasir-SEG) organisée en microservices
Spring Boot, avec un service d'inférence IA en Python / FastAPI qui exploite les
modèles entraînés dans la partie Deep Learning de ce dépôt.

## Organisation

| Dossier | Contenu |
|---|---|
| `docs/sprint1/` | Sprint 1 : architecture microservices (diagramme, fiches, matrice des communications, technologies, justification) |
| `docs/bpmn/`, `docs/uml/`, `docs/latex/` | Sprint 2 : conception détaillée (BPMN, UML, modèles de données, API, événements) |
| `auth-service/` | Comptes, rôles et jetons JWT |
| `api-gateway/` | Point d'entrée unique de l'API, vérification du JWT |
| `exam-image-service/` | Examens et images (REST et gRPC) |
| `segmentation-service/` | Tâches de segmentation |
| `mask-review-service/` | Revue des masques par le radiologue |
| `ai-inference/` | Inférence des modèles (Python / FastAPI) |
| `frontend/` | Interface web Angular |
| `medvision-proto/` | Contrat gRPC partagé |
| `infra/`, `monitoring/`, `docker/`, `scripts/`, `tests/` | Bases PostgreSQL, supervision, images Docker, scripts et tests de charge |

Démarrage avec Docker Compose : voir le [README principal](../README.md#getting-started).
Déploiement sur Kubernetes : voir [`k8s/README.md`](../k8s/README.md).

## Livrables d'architecture et de conception (sprints 1 et 2)

| Fichier | Contenu |
|---|---|
| `docs/MedVision_Dossier_Architecture.pdf` | Dossier d'architecture (sprint 1) |
| `docs/MedVision_Dossier_Conception.pdf` | Dossier de conception détaillée (sprint 2) |
| `docs/architecture_medvision.drawio` | Diagramme d'architecture éditable (draw.io), exports `.png` et `.pdf` |
| `docs/bpmn/*.bpmn` | Processus métier BPMN 2.0 (P1 téléversement, P2 segmentation, P3 revue), ouvrables dans bpmn.io |
| `docs/uml/*.puml` | Sources PlantUML : cas d'utilisation, classes, séquences, modèle de données, architecture interne, topologie RabbitMQ |
| `docs/latex/` | Sources LaTeX à jour des deux dossiers (`dossier_architecture.tex`, `dossier_conception.tex`, compilation pdfLaTeX) |
| `docs/rapport/` | Sources LaTeX de la première version (v1.0) des deux dossiers |

## Méthode de travail

- Une issue GitHub par tâche, avec le label du sprint et la personne assignée.
- Une branche par membre : `sprint1/abderrahman`, `sprint1/hiba`, `sprint1/anas`.
- Intégration dans `main` par Pull Request, relue par un autre membre.
