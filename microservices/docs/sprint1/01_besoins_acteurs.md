# 01 — Besoins et acteurs du système

Tâches couvertes : **T1.1** (besoins fonctionnels et non fonctionnels) et **T1.2** (acteurs du système).
Responsable : Abderrahman Ghazouani.

## 1. Contexte

MedVision Smart (sujet 1.5 [SAI-3]) est une plateforme d'aide à la segmentation de lésions
sur des images médicales : échographies mammaires (BUSI) et images de coloscopie (Kvasir-SEG).
Un radiologue téléverse une image, le système produit automatiquement un masque de la lésion
à l'aide des modèles de deep learning entraînés dans la première partie du projet (U-Net,
U-Net++ et SegFormer), puis un humain compare, corrige et valide ce masque.

Contraintes imposées par le sujet :

- les métadonnées associées aux images sont **fictives** : aucune donnée ne permet d'identifier un patient ;
- l'inférence doit proposer au minimum **U-Net et U-Net++** ;
- la validation finale d'un masque reste **humaine** : l'IA propose, le radiologue décide.

## 2. Besoins fonctionnels

Priorité selon la méthode MoSCoW : **M** = indispensable (Must), **S** = important (Should), **C** = souhaitable (Could).

### 2.1 Gestion des examens et des images

| Code | Besoin | Priorité |
|---|---|---|
| BF-01 | Le radiologue téléverse une image (PNG ou JPEG) accompagnée de métadonnées fictives (jeu de données, modalité, date, commentaire). | M |
| BF-02 | Le système enregistre l'image, lui attribue un identifiant d'examen (`examId`) et renvoie l'adresse de stockage (URI). | M |
| BF-03 | Le radiologue consulte la liste des examens, filtrée par jeu de données, date ou statut. | M |
| BF-04 | Le radiologue consulte le détail d'un examen : image, métadonnées, statut, segmentations associées. | M |
| BF-05 | Le système refuse toute métadonnée identifiante (nom, numéro de dossier, date de naissance). | M |
| BF-06 | Le radiologue supprime un examen qu'il a créé, ainsi que les fichiers associés. | C |

### 2.2 Segmentation automatique

| Code | Besoin | Priorité |
|---|---|---|
| BF-07 | Le radiologue lance la segmentation d'un examen en choisissant un modèle : U-Net, U-Net++ ou SegFormer. | M |
| BF-08 | Le radiologue peut lancer plusieurs modèles sur le même examen pour les comparer. | S |
| BF-09 | Le service d'inférence prétraite l'image (redimensionnement 256 × 256, normalisation), prédit et renvoie un masque binaire avec le temps de calcul. | M |
| BF-10 | Le système enregistre chaque masque produit avec ses métriques : modèle, latence, surface de la lésion. | M |
| BF-11 | Le système indique le statut de chaque segmentation : en cours, terminée, en échec. | M |
| BF-12 | Lorsqu'un masque de vérité terrain existe (images de test BUSI ou Kvasir), le système calcule le Dice et l'IoU du masque prédit. | C |

### 2.3 Revue et validation humaine

| Code | Besoin | Priorité |
|---|---|---|
| BF-13 | À la fin d'une segmentation, une revue « en attente » est créée automatiquement pour le radiologue. | M |
| BF-14 | Le radiologue visualise l'image avec les masques superposés et compare les masques des différents modèles. | M |
| BF-15 | Le radiologue valide un masque tel quel, le corrige (en déposant un masque modifié) ou le rejette, avec un commentaire. | M |
| BF-16 | Le système conserve l'historique complet des décisions : qui, quand, quelle décision, quelle version du masque. | M |
| BF-17 | Après validation, le système calcule le Dice entre le masque proposé par l'IA et le masque validé, pour mesurer l'ampleur des corrections par modèle. | S |
| BF-18 | Le radiologue consulte des statistiques par modèle : taux de validation sans correction, Dice moyen IA / humain, latence moyenne. | C |

### 2.4 Authentification et administration

| Code | Besoin | Priorité |
|---|---|---|
| BF-19 | Un utilisateur s'authentifie et reçoit un jeton d'accès (JWT). | M |
| BF-20 | L'accès aux fonctionnalités dépend du rôle de l'utilisateur (radiologue, administrateur). | M |
| BF-21 | L'administrateur crée, désactive et attribue un rôle aux comptes utilisateurs. | S |
| BF-22 | L'administrateur consulte la liste des modèles disponibles et l'état des services. | C |

## 3. Besoins non fonctionnels

| Code | Catégorie | Exigence | Conséquence sur l'architecture |
|---|---|---|---|
| BNF-01 | Confidentialité | Aucune donnée identifiante n'est stockée ; métadonnées fictives uniquement. | Validation des métadonnées dans exam-image-service. |
| BNF-02 | Sécurité | Toute requête est authentifiée ; les droits dépendent du rôle ; les services internes ne sont pas exposés directement. | API Gateway comme point d'entrée unique, JWT, auth-service. |
| BNF-03 | Performance | Un masque est renvoyé en moins de 2 s par modèle sur CPU (environ 30 ms sur GPU). | Appel synchrone REST vers ai-inference, sans file intermédiaire. |
| BNF-04 | Disponibilité et résilience | Une panne du service IA ne bloque pas la consultation des examens ni la revue des masques déjà produits. | Circuit breaker, timeout et retry (Resilience4j) ; services indépendants. |
| BNF-05 | Découplage | Le travail de revue humaine, plus lent et différé, ne doit pas ralentir ni dépendre de la segmentation. | Événements asynchrones RabbitMQ (`segmentation.terminee`, `masque.valide`). |
| BNF-06 | Fiabilité des messages | Aucun événement n'est perdu ; un message en erreur est isolé pour analyse. | Files durables, ACK manuel, DLQ, consommateurs idempotents. |
| BNF-07 | Traçabilité | L'historique des décisions est conservé ; chaque requête peut être suivie d'un service à l'autre. | Historique dans mask-review-service ; traçage distribué (Zipkin), identifiant de corrélation. |
| BNF-08 | Observabilité | L'état, la latence et le taux d'erreur de chaque service sont visibles en temps réel. | Actuator + Micrometer, Prometheus, Grafana ; endpoint `/metrics` sur ai-inference. |
| BNF-09 | Évolutivité | Le service IA, plus gourmand, peut être répliqué indépendamment des autres. | ai-inference isolé ; découverte de services (Consul). |
| BNF-10 | Maintenabilité | Chaque service est développé, testé et déployé indépendamment, avec sa propre base. | Une base par service ; contrats OpenAPI versionnés (`/api/v1`). |
| BNF-11 | Interopérabilité | Les services Java et Python communiquent par des contrats standards. | REST/JSON ; Consul, compatible avec plusieurs langages. |
| BNF-12 | Portabilité | L'ensemble se lance sur n'importe quel poste avec une seule commande. | Docker et Docker Compose. |
| BNF-13 | Stockage | Les images et les masques (fichiers volumineux) sont stockés hors des bases relationnelles. | Stockage objet MinIO ; PostgreSQL pour les métadonnées. |

## 4. Acteurs du système

### 4.1 Acteurs humains

| Acteur | Description | Actions principales |
|---|---|---|
| **Radiologue** | Utilisateur médical principal. Il soumet des images et reste responsable de la décision finale sur chaque masque. | Se connecter ; téléverser une image ; lancer une segmentation ; comparer les masques ; valider, corriger ou rejeter ; consulter l'historique et les statistiques. |
| **Administrateur** | Responsable de la plateforme. | Gérer les comptes et les rôles ; consulter les modèles disponibles ; surveiller l'état des services (Grafana). |

### 4.2 Acteurs systèmes

| Acteur | Description | Rôle |
|---|---|---|
| **Service d'inférence IA** | Composant Python / FastAPI qui exécute les modèles U-Net, U-Net++ et SegFormer. | Produit les masques à la demande de segmentation-service. |
| **Broker de messages (RabbitMQ)** | Intermédiaire asynchrone. | Transmet les événements `segmentation.terminee` et `masque.valide` entre services. |
| **Outils de supervision** | Prometheus, Grafana, Zipkin. | Collectent métriques et traces, déclenchent les alertes. |

### 4.3 Droits par rôle

| Fonctionnalité | Radiologue | Administrateur |
|---|---|---|
| Téléverser et consulter des examens | Oui | Lecture seule |
| Lancer une segmentation | Oui | Non |
| Valider, corriger ou rejeter un masque | Oui | Non |
| Consulter l'historique et les statistiques | Oui | Oui |
| Gérer les comptes et les rôles | Non | Oui |
| Consulter l'état des services et des modèles | Non | Oui |

## 5. Lien avec la suite du sprint

- Les **besoins fonctionnels** sont regroupés en domaines métier dans `02_decoupage_domaines.md`.
- Les **besoins non fonctionnels** justifient les choix techniques détaillés dans `08_justification_choix.md`.
- Les **rôles** (RADIOLOGUE, ADMIN) sont repris dans la stratégie de sécurité (`06_infrastructure_securite_observabilite.md`).
- Les **acteurs** deviennent les acteurs des diagrammes de cas d'utilisation du sprint 2.
