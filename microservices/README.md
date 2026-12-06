# MedVision Smart — Partie microservices

Plateforme de segmentation de lésions (BUSI, Kvasir-SEG) organisée en microservices
Spring Boot, avec un service d'inférence IA en Python / FastAPI qui exploite les
modèles entraînés dans la partie Deep Learning de ce dépôt.

## Organisation

| Dossier | Contenu |
|---|---|
| `docs/sprint1/` | Sprint 1 : architecture microservices (diagramme, fiches, matrice des communications, technologies, justification) |
| `docs/sprint2/` | Sprint 2 : conception détaillée (BPMN, UML, modèles de données, API, événements) — à venir |

Les dossiers des services (`api-gateway/`, `auth-service/`, `exam-image-service/`,
`segmentation-service/`, `mask-review-service/`, `ai-inference/`) seront créés au
démarrage du développement.

## Livrables d'architecture et de conception (sprints 1 et 2)

| Fichier | Contenu |
|---|---|
| `docs/MedVision_Dossier_Architecture.pdf` | Dossier d'architecture (sprint 1) |
| `docs/MedVision_Dossier_Conception.pdf` | Dossier de conception détaillée (sprint 2) |
| `docs/architecture_medvision.drawio` | Diagramme d'architecture éditable (draw.io), exports `.png` et `.pdf` |
| `docs/bpmn/*.bpmn` | Processus métier BPMN 2.0 (P1 téléversement, P2 segmentation, P3 revue), ouvrables dans bpmn.io |
| `docs/uml/*.puml` | Sources PlantUML : cas d'utilisation, classes, séquences, modèle de données, architecture interne, topologie RabbitMQ |
| `docs/rapport/` | Sources LaTeX des deux dossiers (`dossier_architecture.tex`, `dossier_conception.tex`, compilation pdfLaTeX) |

## Méthode de travail

- Une issue GitHub par tâche, avec le label du sprint et la personne assignée.
- Une branche par membre : `sprint1/abderrahman`, `sprint1/hiba`, `sprint1/anas`.
- Intégration dans `main` par Pull Request, relue par un autre membre.
