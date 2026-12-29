# MedVision Smart sur Kubernetes (Docker Desktop)

Déploiement simple de toute l'application dans un cluster Kubernetes local (cours ch. 18, TP33, RG20).
Chaque service a un **Deployment** (les pods) et un **Service** (son adresse stable dans le cluster).
La configuration est dans un **ConfigMap** (`01-configmap.yaml`), les mots de passe dans un **Secret**
créé à la main depuis `microservices/.env` : il n'est **jamais** versionné.

| Fichier | Contenu |
|---|---|
| `00-namespace.yaml` | espace de noms `medvision` |
| `01-configmap.yaml` | adresses (rabbitmq, consul, minio…), URL des 4 bases, script de création des bases |
| `10` à `13` | PostgreSQL (volume 2 Go), RabbitMQ, MinIO (volume 5 Go), Consul |
| `20` à `25` | auth-service, api-gateway, exam-image-service (REST 8082 + gRPC 9090), segmentation-service, ai-inference, mask-review-service |
| `30-frontend.yaml` | Nginx + Angular |

Seuls le **frontend** (http://localhost:30300) et la **Gateway** (http://localhost:30080) sont ouverts sur le PC
(Service `NodePort`). Les autres services sont en `ClusterIP` : on ne peut les joindre que depuis le cluster,
donc en passant par la Gateway, qui vérifie le JWT et pose les en-têtes X-User-*.

## 1. Préparer

1. Docker Desktop → **Settings → Kubernetes → Enable Kubernetes** (mode **kubeadm**), puis *Apply & restart*.
   Le mode *kind* ne voit pas les images construites en local : garder kubeadm.
2. Vérifier que kubectl parle au bon cluster :
   ```
   kubectl config use-context docker-desktop
   kubectl get nodes
   ```
3. Les images `medvision/<service>:latest` doivent exister en local (construites par le pipeline Jenkins,
   ou par `docker compose build` dans `microservices/`). Vérifier :
   ```
   docker images "medvision/*"
   ```
   Il en faut 7 : auth-service, api-gateway, exam-image-service, segmentation-service, mask-review-service,
   ai-inference et frontend. Les manifestes utilisent `imagePullPolicy: IfNotPresent` : Kubernetes prend l'image
   locale et ne cherche pas de registre.
4. Poids des modèles pour ai-inference : copier le dossier `poids_v2_fp16` dans `C:\medvision\poids_v2_fp16`
   (ou changer le chemin `hostPath` dans `24-ai-inference.yaml`).

## 2. Déployer

Depuis la racine du dépôt :

```
kubectl apply -f k8s/00-namespace.yaml
kubectl create secret generic medvision-secrets -n medvision --from-env-file=microservices/.env
kubectl apply -f k8s/
kubectl get pods -n medvision -w
```

Le Secret reprend les clés du `.env` : `POSTGRES_USER`, `POSTGRES_PASSWORD`, `RABBITMQ_USER`, `RABBITMQ_PASSWORD`,
`MINIO_USER`, `MINIO_PASSWORD`, et en option `ADMIN_EMAIL` / `ADMIN_PASSWORD` (premier compte administrateur).

Les pods Java mettent 1 à 2 minutes à passer `READY 1/1` (la *startupProbe* leur laisse jusqu'à 3 minutes).
Quitter le `-w` avec Ctrl+C, puis :

- application : http://localhost:30300
- Gateway : http://localhost:30080/actuator/health
- Consul (annuaire) : `kubectl port-forward -n medvision svc/consul 8500:8500` puis http://localhost:8500
- RabbitMQ : `kubectl port-forward -n medvision svc/rabbitmq 15672:15672` puis http://localhost:15672

## 3. Démo : répartition de charge

```
kubectl scale deployment segmentation-service -n medvision --replicas=2
kubectl get pods -n medvision -l app=segmentation-service -o wide
```

Deux pods `segmentation-service-…` tournent, chacun avec sa propre adresse IP. Chacun s'enregistre dans Consul
avec le nom de son pod (2 instances visibles dans Consul), et la Gateway répartit les appels entre les deux.
Lancer quelques segmentations depuis l'application, puis voir que les deux pods ont travaillé :

```
kubectl logs -n medvision -l app=segmentation-service --prefix --tail=20
```

Revenir à un seul pod : `kubectl scale deployment segmentation-service -n medvision --replicas=1`.

## 4. Commandes utiles

```
kubectl get all -n medvision                                  # tout ce qui tourne
kubectl describe pod -n medvision <nom-du-pod>                # pourquoi un pod ne démarre pas
kubectl logs -n medvision deployment/exam-image-service       # journaux d'un service
kubectl rollout restart deployment -n medvision               # redémarrer tous les services (après une nouvelle image)
```

Changer un mot de passe : modifier `microservices/.env`, puis

```
kubectl delete secret medvision-secrets -n medvision
kubectl create secret generic medvision-secrets -n medvision --from-env-file=microservices/.env
kubectl rollout restart deployment -n medvision
```

Tout supprimer (bases et fichiers MinIO compris) : `kubectl delete namespace medvision`

## À savoir

- `auth-service` reste à **1 replica** : ses clés RSA (signature des JWT) sont créées en mémoire au démarrage,
  deux pods auraient deux clés différentes.
- `exam-image-service` est joint en gRPC par `segmentation-service` via le Service (`static://exam-image-service:9090`).
- Une instance supprimée (pod arrêté) est retirée de Consul au bout d'une minute, et la Gateway n'utilise que
  les instances en bonne santé (`SPRING_CLOUD_CONSUL_DISCOVERY_QUERY_PASSING`).

## Résultat du test

Test réalisé les 28 et 29 décembre 2026 sur Docker Desktop (kubeadm, Kubernetes v1.34.1).

![Pods, services et passage à 2 replicas](../docs/images/k8s-pods-services-scale.png)

*Tous les pods sont `READY 1/1`. Seuls le frontend (30300) et la Gateway (30080) sont exposés en `NodePort`, les autres services restent internes (`ClusterIP`). `ai-inference` tourne avec 2 replicas.*

![Application MedVision servie par Kubernetes](../docs/images/k8s-application.png)

*Le tableau de bord, ouvert sur http://localhost:30300 (Service `NodePort` du frontend).*

![Segmentation SegFormer dans le cluster](../docs/images/k8s-segmentation.png)

*Segmentation SegFormer d'une échographie du jeu public BUSI, image `malignant (123)` : masque de 26 527 px, Dice de 0,899 (0,896 dans notre étude).*
