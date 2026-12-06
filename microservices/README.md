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

## Méthode de travail

- Une issue GitHub par tâche, avec le label du sprint et la personne assignée.
- Une branche par membre : `sprint1/abderrahman`, `sprint1/hiba`, `sprint1/anas`.
- Intégration dans `main` par Pull Request, relue par un autre membre.
