# 02 — Domaines métier et découpage en microservices

Tâches couvertes : **T1.3** (domaines métier et responsabilités) et **T1.4** (décomposition en
microservices indépendants). Responsable : Abderrahman Ghazouani.
Ce document s'appuie sur les besoins numérotés de `01_besoins_acteurs.md`.

## 1. Démarche

Le découpage suit l'approche **Domain-Driven Design** présentée dans le cours (chapitre 13) :
on identifie d'abord les **domaines métier** (bounded contexts), chacun avec son vocabulaire,
ses règles et ses données, puis on fait correspondre à chaque domaine un microservice.
Le découpage par couche technique (un service « base de données », un service « API »…) est
écarté, car il crée un couplage fort entre services.

Critères de découpage retenus (chapitre 13, « critères de découpage optimal ») :

1. **Cohésion métier** : ce qui change ensemble reste ensemble.
2. **Propriété des données** : chaque donnée a un seul service propriétaire, seul autorisé à la modifier.
3. **Scalabilité différenciée** : les traitements lourds (traitement d'images) sont isolés.
4. **Indépendance technologique** : un service peut utiliser une technologie différente sans impacter les autres.
5. **Granularité raisonnable** : ni « nanoservices », ni « monolithe distribué ».

## 2. Domaines métier identifiés (T1.3)

### 2.1 Domaine « Examens et images »

| Élément | Contenu |
|---|---|
| Responsabilité | Recevoir, stocker et mettre à disposition les images et leurs métadonnées fictives. |
| Vocabulaire | Examen, image, métadonnées, jeu de données (BUSI, Kvasir-SEG), modalité, statut de l'examen. |
| Règles métier | Aucune donnée identifiante ; formats acceptés PNG/JPEG ; un examen = une image. |
| Données possédées | Examens, métadonnées, fichiers image. |
| Besoins couverts | BF-01 à BF-06, BNF-01, BNF-13 |

### 2.2 Domaine « Segmentation »

| Élément | Contenu |
|---|---|
| Responsabilité | Orchestrer les demandes de segmentation, conserver les masques produits et leurs métriques. |
| Vocabulaire | Tâche de segmentation, modèle, masque prédit, latence, surface de lésion, Dice, IoU, statut (en cours, terminée, échec). |
| Règles métier | Une segmentation porte sur un examen existant et un modèle disponible ; plusieurs modèles par examen sont possibles ; le Dice n'est calculé que si une référence existe. |
| Données possédées | Tâches de segmentation, masques prédits, métriques. |
| Besoins couverts | BF-07, BF-08, BF-10 à BF-12, BF-17 (calcul du Dice IA / humain), BNF-04 |

### 2.3 Domaine « Inférence IA » (sous-domaine technique du domaine Segmentation)

| Élément | Contenu |
|---|---|
| Responsabilité | Exécuter les modèles de deep learning : prétraitement, prédiction, seuillage. |
| Vocabulaire | Modèle (U-Net, U-Net++, SegFormer), poids, prétraitement, probabilité, seuil, masque binaire. |
| Règles métier | Image redimensionnée en 256 × 256 et normalisée ; seuil de 0,5 ; le masque est renvoyé à la taille d'origine. |
| Données possédées | Aucune donnée métier (service sans état) ; uniquement les fichiers de poids des modèles. |
| Besoins couverts | BF-09, BF-22 (liste des modèles), BNF-03, BNF-09 |

### 2.4 Domaine « Revue humaine »

| Élément | Contenu |
|---|---|
| Responsabilité | Permettre la comparaison, la correction et la validation des masques par un humain, avec historique. |
| Vocabulaire | Revue, décision (validé, corrigé, rejeté), masque corrigé, commentaire, version, historique. |
| Règles métier | Une revue est créée à la fin de chaque segmentation ; seul un radiologue décide ; chaque décision est historisée et non modifiable. |
| Données possédées | Revues, décisions, masques corrigés, historique. |
| Besoins couverts | BF-13 à BF-16, BF-18, BNF-07 |

### 2.5 Domaine « Identité et accès »

| Élément | Contenu |
|---|---|
| Responsabilité | Authentifier les utilisateurs et gérer leurs rôles. |
| Vocabulaire | Utilisateur, compte, rôle (RADIOLOGUE, ADMIN), jeton JWT. |
| Règles métier | Mot de passe stocké chiffré (BCrypt) ; jeton à durée de vie courte ; un compte désactivé ne peut plus se connecter. |
| Données possédées | Comptes utilisateurs et rôles. |
| Besoins couverts | BF-19 à BF-21, BNF-02 |

## 3. Décomposition en microservices (T1.4)

### 3.1 Correspondance domaines → microservices

| Domaine | Microservice | Technologie | Stockage propre |
|---|---|---|---|
| Examens et images | **exam-image-service** | Java / Spring Boot | PostgreSQL `exam_db` + MinIO (bucket `images`) |
| Segmentation | **segmentation-service** | Java / Spring Boot | PostgreSQL `segmentation_db` + MinIO (bucket `masks`) |
| Inférence IA | **ai-inference** | Python / FastAPI, PyTorch | Aucun (sans état) ; fichiers de poids |
| Revue humaine | **mask-review-service** | Java / Spring Boot | PostgreSQL `review_db` + MinIO (bucket `reviewed-masks`) |
| Identité et accès | **auth-service** | Java / Spring Boot, Spring Security | PostgreSQL `auth_db` |

Les quatre premiers services sont ceux imposés par la fiche du sujet (section 1.5.7).
**auth-service** est ajouté pour répondre à la tâche T1.11 (stratégie de sécurité).

Services d'infrastructure (hors domaines métier, détaillés dans `06_infrastructure_securite_observabilite.md`) :
**api-gateway** (Spring Cloud Gateway), **Consul** (découverte de services et configuration),
**RabbitMQ**, **MinIO**, **Prometheus / Grafana**, **Zipkin**.

### 3.2 Propriété des données

| Donnée | Propriétaire unique | Autres services | Accès autorisé |
|---|---|---|---|
| Examen et image d'origine | exam-image-service | segmentation-service, mask-review-service | Lecture via `GET /api/v1/exams/{id}` |
| Masque prédit et métriques | segmentation-service | mask-review-service | Lecture via API ; notification par l'événement `segmentation.terminee` |
| Décision et masque validé | mask-review-service | segmentation-service, exam-image-service | Notification par l'événement `masque.valide` |
| Compte et rôle | auth-service | tous, via le jeton | Rôle lu dans le JWT, jamais dans la base d'auth-service |

Aucun service n'accède directement aux tables d'un autre : l'échange passe toujours par une API
REST ou par un événement (principe « une base par service », chapitre 13).

### 3.3 Relations entre domaines (carte de contexte)

```
                      auth-service (fournit l'identité à tous, via JWT)

exam-image-service ──(fournit l'image)──► segmentation-service ──(demande l'inférence)──► ai-inference
        ▲                                     │        ▲
        │                                     │        │
        └──(statut « validé »)── masque.valide │        │ masque.valide (Dice IA / humain)
                                              ▼        │
                              segmentation.terminee ──► mask-review-service
```

- **exam-image-service** est en amont : il fournit les images et ne dépend d'aucun service métier.
- **segmentation-service** orchestre : il lit l'image, appelle ai-inference, publie `segmentation.terminee`.
- **mask-review-service** réagit aux segmentations terminées et publie `masque.valide`.
- **ai-inference** est un fournisseur technique, appelé uniquement par segmentation-service.

## 4. Justification du découpage

### 4.1 Pourquoi ai-inference est séparé de segmentation-service

1. **Technologie différente** : les modèles sont en PyTorch (Python) ; les services métier sont en Java.
2. **Charge différente** : l'inférence est le traitement le plus lourd (calcul sur image, GPU possible) ;
   le cours recommande d'isoler le traitement d'images pour le dimensionner indépendamment.
3. **Cycle de vie différent** : un nouveau modèle ou de nouveaux poids peuvent être déployés
   sans redéployer la logique métier de segmentation.
4. **Responsabilité unique** : segmentation-service gère le métier (tâches, historique, métriques) ;
   ai-inference ne fait que calculer, sans état.

### 4.2 Pourquoi la revue est un service distinct de la segmentation

Les deux domaines n'ont ni le même acteur (machine contre humain), ni le même rythme (quelques
millisecondes contre plusieurs minutes ou jours), ni les mêmes règles (calcul automatique contre
décision historisée). Les réunir obligerait à redéployer la revue à chaque évolution des modèles.

### 4.3 Découpages envisagés puis écartés

| Proposition | Décision | Raison |
|---|---|---|
| Un service par modèle (unet-service, unetpp-service, segformer-service) | Écartée | « Nanoservices » : trois services identiques, coût d'exploitation multiplié sans bénéfice. Un seul ai-inference charge les trois modèles. |
| Un notification-service séparé | Écartée | Pas de canal de notification externe (e-mail, SMS) dans le sujet ; l'événement RabbitMQ suffit à créer la revue en attente. |
| Un metrics-service séparé pour les statistiques | Écartée | Les métriques appartiennent au domaine Segmentation ; les séparer créerait un « monolithe distribué » (données partagées). |
| Un registre de modèles MLflow | Reportée (option) | Les poids sont publiés dans la Release GitHub `v2-modeles` ; MLflow n'apporte pas de valeur suffisante pour le périmètre du projet. |
| Fusionner exam-image et mask-review | Écartée | Domaines et propriétaires de données différents ; la revue évolue indépendamment de la gestion des images. |

### 4.4 Vérification des critères

| Critère | Vérification |
|---|---|
| Déploiement indépendant | Chaque service a son propre conteneur Docker et son propre cycle de version. |
| Une base par service | Quatre bases PostgreSQL distinctes ; ai-inference est sans état. |
| Responsabilité unique | Chaque service correspond à un seul domaine (tableau 3.1). |
| Granularité | Cinq services métier : chacun est compréhensible par une personne et réalisable en un sprint. |
| Pas de monolithe distribué | Aucun accès direct aux tables d'un autre service ; échanges par API ou événements uniquement. |
