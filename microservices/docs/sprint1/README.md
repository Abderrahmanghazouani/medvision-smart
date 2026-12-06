# Sprint 1 — Définition de l'architecture microservices

Durée : 3 jours. Objectif : proposer une architecture microservices complète,
cohérente et adaptée au sujet 1.5 [SAI-3].

## Choix validés par l'équipe

| Domaine | Choix |
|---|---|
| Services métier | exam-image-service, segmentation-service, mask-review-service (Spring Boot) |
| Service IA | ai-inference (Python / FastAPI, PyTorch) : U-Net, U-Net++ et SegFormer |
| Sécurité | auth-service (Spring Security + JWT), jeton vérifié à l'API Gateway |
| Infrastructure | Spring Cloud Gateway, Consul (découverte de services et configuration clé-valeur) |
| Données | PostgreSQL, une base par service ; MinIO pour les images et les masques |
| Synchrone | REST (OpenFeign entre services Spring) |
| Asynchrone | RabbitMQ, uniquement pour `segmentation.terminee` et `masque.valide` (avec DLQ) |
| Résilience | Resilience4j (timeout, retry, circuit breaker) sur l'appel à ai-inference |
| Observabilité | Actuator + Micrometer, Prometheus, Grafana, Zipkin |
| Déploiement | Docker, Docker Compose |

## Répartition des tâches

| Membre | Tâches | Livrables |
|---|---|---|
| Abderrahman | T1.1, T1.2, T1.3, T1.4, T1.13, T1.14 | Besoins et acteurs, découpage, diagramme global, rapport de justification, fiche ai-inference |
| Hiba | T1.5, T1.6, T1.7, T1.11 | Fiches exam-image-service, mask-review-service, auth-service ; tableau des technologies et des bases de données ; stratégie de sécurité |
| Anas | T1.8, T1.9, T1.10, T1.12 | Fiche segmentation-service ; matrice des communications ; fiche infrastructure (Gateway, Consul) ; résilience, monitoring et traçage |

## Fichiers attendus dans ce dossier

| Fichier | Responsable |
|---|---|
| `01_besoins_acteurs.md` | Abderrahman |
| `02_decoupage_domaines.md` | Abderrahman |
| `03_fiches_microservices.md` | Hiba (exam-image, mask-review, auth), Anas (segmentation), Abderrahman (ai-inference) |
| `04_technologies_bases.md` | Hiba |
| `05_matrice_communications.md` | Anas |
| `06_infrastructure_securite_observabilite.md` | Anas (infrastructure, résilience, monitoring), Hiba (sécurité) |
| `07_diagramme_architecture.drawio` et `.png` | Abderrahman, avec relecture de toute l'équipe |
| `08_justification_choix.md` | Abderrahman (assemblage des justifications de chacun) |

## Planning

| Jour | Travail |
|---|---|
| Jour 1 | Réunion de validation (besoins, acteurs, liste des services), puis début des fiches |
| Jour 2 | Chacun termine ses livrables et ouvre sa Pull Request |
| Jour 3 | Assemblage du diagramme et du rapport, relecture croisée, fusion dans `main` |
