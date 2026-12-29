# MedVision Smart

*AI-assisted lesion segmentation, validated by the radiologist*

MedVision Smart is an open-source microservices platform that brings deep-learning lesion segmentation into a clinical-style workflow. A radiologist uploads a breast ultrasound or colonoscopy image, obtains a mask from one of six deployed networks (U-Net, U-Net++ and SegFormer trained on BUSI and Kvasir-SEG), then **validates, corrects or rejects** it. Every decision is stored, and the agreement between the AI mask and the validated mask (Dice) is computed automatically.

**Project 1.5 [SAI-3]** · Deep Learning & Microservices module · 5IIR, EMSI Marrakesh, 2026–2027

![Java](https://img.shields.io/badge/Java_17-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring_Boot_3-6DB33F?style=for-the-badge&logo=springboot&logoColor=white)
![Python](https://img.shields.io/badge/Python_3.11-3776AB?style=for-the-badge&logo=python&logoColor=white)
![FastAPI](https://img.shields.io/badge/FastAPI-009688?style=for-the-badge&logo=fastapi&logoColor=white)
![PyTorch](https://img.shields.io/badge/PyTorch-EE4C2C?style=for-the-badge&logo=pytorch&logoColor=white)
![Angular](https://img.shields.io/badge/Angular-DD0031?style=for-the-badge&logo=angular&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL_16-4169E1?style=for-the-badge&logo=postgresql&logoColor=white)
![RabbitMQ](https://img.shields.io/badge/RabbitMQ-FF6600?style=for-the-badge&logo=rabbitmq&logoColor=white)
![MinIO](https://img.shields.io/badge/MinIO-C72E49?style=for-the-badge&logo=minio&logoColor=white)
![Consul](https://img.shields.io/badge/Consul-F24C53?style=for-the-badge&logo=consul&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-2496ED?style=for-the-badge&logo=docker&logoColor=white)
![Kubernetes](https://img.shields.io/badge/Kubernetes-326CE5?style=for-the-badge&logo=kubernetes&logoColor=white)
![Jenkins](https://img.shields.io/badge/Jenkins-D24939?style=for-the-badge&logo=jenkins&logoColor=white)
![SonarCloud](https://img.shields.io/badge/SonarCloud-F3702A?style=for-the-badge&logo=sonarcloud&logoColor=white)
![Prometheus](https://img.shields.io/badge/Prometheus-E6522C?style=for-the-badge&logo=prometheus&logoColor=white)
![Grafana](https://img.shields.io/badge/Grafana-F46800?style=for-the-badge&logo=grafana&logoColor=white)
![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg?style=for-the-badge)

---

## Table of Contents

- [Features](#features)
- [Software Architecture](#software-architecture)
- [Microservices](#microservices)
- [Deep-learning models](#deep-learning-models)
- [Repository structure](#repository-structure)
- [Getting Started](#getting-started)
- [Usage](#usage)
- [API overview](#api-overview)
- [Monitoring and tracing](#monitoring-and-tracing)
- [Kubernetes deployment](#kubernetes-deployment)
- [CI/CD pipeline](#cicd-pipeline)
- [Tests and load tests](#tests-and-load-tests)
- [Screenshots](#screenshots)
- [Limitations](#limitations)
- [Contributors](#contributors)
- [Contact](#contact)
- [License](#license)

---

## Features

- **Secure access** — sign-in, token refresh, accounts and two roles (radiologist, administrator); JWT signed with RS256 and verified at the gateway.
- **Examination management** — upload of an image with its metadata (dataset family, modality, comment), storage in MinIO, status tracking (*uploaded → segmented → validated*).
- **AI segmentation on demand** — choice among six deployed models; the mask, processing time, lesion area and model used are stored with the examination.
- **Human validation** — a review queue where the radiologist validates the AI mask, provides a corrected mask or rejects it, with a comment and a full decision history.
- **Quality feedback** — automatic AI–radiologist Dice and statistics per model on the dashboard.
- **Model catalogue** — administrator view of the loaded models; the inference service reports itself unavailable if a model fails to load.
- **Observability** — Prometheus metrics, Grafana dashboard and Zipkin distributed tracing.
- **Automated delivery** — Jenkins pipeline (37 stages) with tests, coverage, secret scan, image scan, static analysis and deployment.

## Software Architecture

![MedVision Smart architecture](docs/images/architecture.png)

The platform is made of **six microservices** behind a single gateway:

- **Gateway and discovery** — all client requests go through `api-gateway` (Spring Cloud Gateway), which validates the JWT, checks roles and routes to services registered in **Consul**. The inference endpoint is *not* exposed by the gateway: only `segmentation-service` can call it.
- **Communication** — REST for client requests; **gRPC** between `segmentation-service` and `exam-image-service` to fetch image bytes (contract in `medvision-proto`); **RabbitMQ events** for the workflow:
  - `segmentation.terminee` (segmentation finished) → creates a pending review and updates the examination status;
  - `masque.valide` (mask validated) → triggers the AI–human Dice and marks the examination as validated.

  Queues are durable, acknowledged manually, each has a dead-letter queue, and consumers are idempotent.
- **Data** — one PostgreSQL database per service; images and masks in MinIO buckets; model weights in a read-only volume.
- **Resilience** — Resilience4j retry and circuit breaker around the inference call.

The detailed design (BPMN processes, UML diagrams, data models, event topology) is in [`microservices/docs/`](microservices/docs).

Sequence of an assisted segmentation (source: [`docs/images/sequence_medvision.drawio`](docs/images/sequence_medvision.drawio)):

![Sequence of an assisted segmentation](docs/images/sequence_medvision.png)

## Microservices

| Service | Port | Responsibility | Storage | Stack |
|---|---|---|---|---|
| `api-gateway` | 8080 | single entry point, JWT validation, roles, routing, CORS | — | Spring Cloud Gateway, Consul |
| `auth-service` | 8081 | sign-in, refresh, accounts, roles, JWT issuing (JWKS) | `auth_db` | Spring Security |
| `exam-image-service` | 8082 (REST), 9090 (gRPC) | examinations, images, metadata, status | `exam_db`, bucket `images` | Spring Data JPA, gRPC server |
| `segmentation-service` | 8083 | segmentation tasks, AI masks, latency, AI–human Dice | `segmentation_db`, bucket `masks` | gRPC client, Resilience4j, RabbitMQ |
| `ai-inference` | 8000 | preprocessing, prediction, binary mask (stateless) | 6 weight files (FP16) | FastAPI, PyTorch, SMP |
| `mask-review-service` | 8084 | review queue, correction, validation, history | `review_db`, bucket `reviewed-masks` | Spring Data JPA, RabbitMQ |
| `frontend` | 4300 | web console for radiologists and administrators | — | Angular 22, Nginx |

Infrastructure: PostgreSQL 16 (5432), RabbitMQ (5672, console 15672), MinIO (9100, console 9101), Consul (8500).

## Deep-learning models

The served networks come from a comparison of **seven algorithms** (Otsu, simple CNN, U-Net, U-Net++, Attention U-Net, DeepLabV3+, SegFormer) under one protocol: near-duplicate images grouped before a stratified 70/15/15 split, 256×256 inputs, BCE + Dice loss, early stopping, **five seeds**, and a single evaluation on the test set.

| Network (encoder) | Test Dice BUSI | Test Dice Kvasir-SEG | Params | GPU time / image |
|---|---|---|---|---|
| U-Net (ResNet34) | 0.740 ± 0.018 | 0.891 ± 0.007 | 24.4 M | 13.5 ms |
| U-Net++ (ResNet34) | 0.755 ± 0.028 | 0.890 ± 0.012 | 26.1 M | 15.5 ms |
| **SegFormer (MiT-B2)** | **0.781 ± 0.026** | **0.916 ± 0.005** | 24.7 M | 25.8 ms |

Datasets: [BUSI](https://www.kaggle.com/datasets/aryashah2k/breast-ultrasound-images-dataset) (breast ultrasound) and [Kvasir-SEG](https://datasets.simula.no/kvasir-seg/) (colonoscopy).
The full study (data cleaning, statistics, ablations, notebooks and reports) is documented in [`deep-learning/README.md`](deep-learning/README.md).

## Repository structure

```
medvision-smart/
├── README.md                  this file
├── Licence.txt                MIT licence
├── Jenkinsfile                CI/CD pipeline (37 stages)
├── sonar-project.properties   SonarCloud configuration
├── .gitleaks.toml, .trivyignore
├── deep-learning/             PART 1 — model study (notebooks, training, evaluation, reports)
├── microservices/             PART 2 — platform
│   ├── api-gateway/  auth-service/  exam-image-service/
│   ├── segmentation-service/  mask-review-service/  ai-inference/
│   ├── medvision-proto/       shared gRPC contract (Protocol Buffers)
│   ├── frontend/              Angular web console
│   ├── docker-compose.yml     whole platform + infrastructure
│   ├── docker-compose.monitoring.yml   Prometheus, Grafana, Zipkin
│   ├── monitoring/            Prometheus configuration, Grafana dashboard
│   ├── tests/jmeter/          load-test plan, scripts and raw results
│   ├── scripts/               start and deployment-check scripts (PowerShell)
│   └── docs/                  architecture and design files (draw.io, BPMN, UML, LaTeX)
├── docs/images/               figures used in this README
├── k8s/                       Kubernetes manifests (Docker Desktop)
└── article/                   SoftwareX article
```

## Getting Started

### Prerequisites

- [Docker Desktop](https://www.docker.com/products/docker-desktop/) (Docker Engine + Compose v2), 8 GB of RAM allocated recommended
- Git
- For development only: JDK 17, Maven 3.9, Python ≥ 3.11, Node.js 20

### 1. Clone the repository

```bash
git clone https://github.com/Abderrahmanghazouani/medvision-smart.git
cd medvision-smart/microservices
```

### 2. Configure the environment

Copy the template and fill in your own values (this file is ignored by Git — never commit it):

```bash
cp .env.example .env
```

| Variable | Used by |
|---|---|
| `POSTGRES_USER`, `POSTGRES_PASSWORD` | PostgreSQL and all Spring services |
| `RABBITMQ_USER`, `RABBITMQ_PASSWORD` | RabbitMQ and the services that publish or consume events |
| `MINIO_USER`, `MINIO_PASSWORD` | MinIO and the services that store images or masks |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | first administrator account, created at start-up if none exists |
| `GRAFANA_PASSWORD` | Grafana admin password (monitoring stack only) |
| `MODEL_WEIGHTS_DIR` | optional, folder of the model weights (default `../poids_v2_fp16`) |

### 3. Download the model weights

Download the FP16 weights from the [GitHub Releases](https://github.com/Abderrahmanghazouani/medvision-smart/releases) and extract them into `poids_v2_fp16/` at the root of the repository (six files named `<dataset>_<model>_graine0_fp16.pth`).

### 4. Start the platform

```bash
docker compose up -d --build          # all services, databases, broker, storage
docker compose ps                     # wait until every service is healthy
```

Optional monitoring stack:

```bash
docker compose -f docker-compose.yml -f docker-compose.monitoring.yml up -d
```

### 5. Open the application

| URL | Content |
|---|---|
| http://localhost:4300 | web console (sign in with `ADMIN_EMAIL` / `ADMIN_PASSWORD`) |
| http://localhost:8080/actuator/health | gateway health |
| http://localhost:8500 | Consul (registered services and health checks) |
| http://localhost:15672 | RabbitMQ management console |
| http://localhost:9101 | MinIO console |
| http://localhost:3000 · :9092 · :9411 | Grafana · Prometheus · Zipkin (monitoring stack) |

## Usage

1. **Sign in** as administrator and create a radiologist account (*Accounts*).
2. **Upload an examination** (*Examinations → Upload*): image, dataset family (BUSI or Kvasir-SEG), modality and comment.
3. **Run a segmentation** from the examination page: choose U-Net, U-Net++ or SegFormer. The mask is shown over the image with the processing time and lesion area.
4. **Review the mask** (*Review*): validate it, provide a corrected mask (black-and-white PNG of the same size) or reject it, with an optional comment.
5. **Follow the results** on the dashboard: number of segmentations, mean AI–radiologist Dice and mean latency per model; the *History* page keeps every decision.

## Demo Video

The following demonstration presents the complete MedVision Smart
workflow, from medical image upload and AI-assisted segmentation
to human validation, traceability and microservices supervision.



https://github.com/user-attachments/assets/74467e9e-4915-4b32-ad36-156dc6f6993e





### Demonstration workflow

| Timestamp | Feature |
|---|---|
| 00:00 | Radiologist authentication |
| 00:15 | Dashboard and Dice metrics |
| 00:30 | Kvasir-SEG image upload |
| 00:50 | SegFormer segmentation |
| 01:20 | U-Net++ model comparison |
| 01:40 | Radiologist review and mask validation |
| 02:10 | Decision history |
| 02:20 | AI model catalogue |
| 02:35 | Microservices monitoring with Consul |

## API overview

All routes are prefixed with `/api/v1` and called through the gateway (`http://localhost:8080`) with `Authorization: Bearer <token>`.

| Method | Route | Description |
|---|---|---|
| `POST` | `/auth/login`, `/auth/refresh` | obtain or refresh a JWT |
| `GET` | `/auth/jwks` | public keys used by the gateway |
| `GET/POST` | `/users` | list and create accounts (administrator) |
| `PATCH/PUT` | `/users/{id}/statut`, `/users/{id}/roles` | enable or disable an account, change its roles |
| `POST/GET/DELETE` | `/exams`, `/exams/{id}`, `/exams/{id}/image` | upload, list, read and delete examinations and images |
| `POST/GET` | `/segmentations`, `/segmentations?examId=`, `/segmentations/{id}/mask`, `/segmentations/stats` | run segmentations, read masks and statistics |
| `GET` | `/models` | models loaded by the inference service |
| `GET/POST` | `/reviews`, `/reviews/{id}/decision`, `/reviews/{id}/historique`, `/reviews/{id}/masque-valide` | review queue, decision (multipart), history, validated mask |

OpenAPI documentation (Swagger UI) is available at `/swagger-ui.html` on `exam-image-service` (8082) and `mask-review-service` (8084).

## Monitoring and tracing

- Every Spring service exposes `/actuator/health` and `/actuator/prometheus` (including HTTP latency histograms).
- **Prometheus** scrapes all services; the provisioned **Grafana** dashboard *MedVision Smart: services* shows services up, requests per second, p95 latency and 5xx errors.
- **Zipkin** receives the traces of the gateway and the services (Micrometer Tracing with Brave). Tracing is off by default and enabled by the monitoring compose file (`TRACING_ENABLED=true`).

## Kubernetes deployment

The [`k8s/`](k8s) folder deploys the whole platform on the Kubernetes cluster of Docker Desktop: one Deployment and Service per microservice, a ConfigMap, a Secret created from your `.env` (never committed), persistent volumes, and readiness and start-up probes.

```bash
kubectl apply -f k8s/
kubectl -n medvision get pods
kubectl -n medvision scale deployment ai-inference --replicas=2
```

The web console is then available at http://localhost:30300 and the gateway at http://localhost:30080. See [`k8s/README.md`](k8s/README.md) for the secret creation and the full procedure.

## CI/CD pipeline

![Jenkins pipeline](docs/images/pipeline-jenkins.png)

The declarative [`Jenkinsfile`](Jenkinsfile) is run from Jenkins on the `develop` branch (about one hour on a laptop). Jenkins runs locally and cannot be reached by a GitHub webhook, so builds are started manually; automatic triggering (`pollSCM`) is planned. Its stages:

1. **Checkout** and **preparation** (scanner caches).
2. **Gitleaks** — secret detection in the recent Git history.
3. **Start infrastructure** — PostgreSQL, RabbitMQ, MinIO, Consul.
4. **Six parallel branches**, one per service: **build and tests** (JUnit + Testcontainers for PostgreSQL and RabbitMQ, pytest for inference) with **JaCoCo** coverage → **Docker image** + **Trivy** vulnerability scan → **deployment**.
5. **SonarCloud** static analysis (quality gate reported on the SonarCloud dashboard).
6. **Frontend** — tests, production build, image, Trivy scan, deployment.
7. **Final verification** — every service *passing* in Consul and reachable through the gateway.

Reports (JaCoCo, Trivy, Gitleaks) are archived as build artifacts.

## Tests and load tests

- **Unit and integration tests** — 91 JUnit tests in the Spring services (integration tests run real PostgreSQL and RabbitMQ containers with Testcontainers) and pytest tests for the inference API. Run them with `mvn verify` in `microservices/` and `pytest` in `microservices/ai-inference/`.
- **Load tests** — Apache JMeter 5.6.3, read routes through the gateway, measured on a plateau after ramp-up ([`microservices/tests/jmeter/`](microservices/tests/jmeter)):

| Virtual users | Plateau | Requests | Requests/s | Mean | P95 | P99 | Errors |
|---|---|---|---|---|---|---|---|
| 10 | 120 s | 261,300 | 2,178 | 4.9 ms | 7 ms | 9 ms | 0 % |
| 50 | 180 s | 517,567 | 2,875 | 18.6 ms | 47 ms | 65 ms | 0 % |
| 100 | 180 s | 495,687 | 2,754 | 39.3 ms | 115 ms | 208 ms | 0 % |

All 1,274,554 requests returned HTTP 200. Measurements come from a single machine with closed-loop users: they describe the behaviour of the platform, not a production capacity.

## Screenshots

The web console is in French (the platform was built for a Moroccan engineering programme).

| Sign-in | Dashboard |
|---|---|
| ![Sign-in](docs/images/screen-login.png) | ![Dashboard](docs/images/screen-dashboard.png) |
| **Examinations** | **Review history** |
| ![Examinations](docs/images/screen-examinations.png) | ![Review history](docs/images/screen-history.png) |
| **Examination with AI mask** | **Radiologist review** |
| ![Examination detail](docs/images/screen-examination.png) | ![Review screen](docs/images/screen-review.png) |
| **Model catalogue (administrator)** | |
| ![Models](docs/images/screen-models.png) | |

## Limitations

- Models are trained and evaluated on public datasets only (BUSI, Kvasir-SEG); no external clinical validation.
- In the default Docker deployment, inference runs on CPU: about 2–5 s of model inference per image on a laptop CPU (Intel Core i5-8365U), against 15–26 ms on an RTX 3060 GPU.
- MedVision Smart is a research and teaching prototype, **not a certified medical device**; its outputs must not be used for clinical decisions.

## Contributors

- **Abderrahman Ghazouani** — EMSI Marrakesh
- **Hibatalah Hamrani** ([@Hiba-hamrani](https://github.com/Hiba-hamrani)) — EMSI Marrakesh
- **Mohammed Anas Latifi** — EMSI Marrakesh

Supervised by **Pr. Oumayma Ouedrhiri** (EMSI) and **Pr. Mohamed Lachgar** ([ResearchGate](https://www.researchgate.net/profile/Mohamed-Lachgar)).

## Contact

For questions, feedback or support, open an [issue](https://github.com/Abderrahmanghazouani/medvision-smart/issues) or write to:

- **Abderrahman Ghazouani**: ghazouaniabderrahman447@gmail.com
- **Hibatalah Hamrani**: Hibahamrani2020@gmail.com
- **Mohammed Anas Latifi**: Anaslatifi39@gmail.com

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/my-feature`)
3. Commit your changes
4. Push the branch and open a pull request to `develop`

## License

This project is released under the [MIT License](Licence.txt).

## Acknowledgments

- BUSI dataset (Al-Dhabyani et al., 2020) and Kvasir-SEG dataset (Jha et al., 2020)
- [Segmentation Models PyTorch](https://github.com/qubvel-org/segmentation_models.pytorch)
- EMSI Marrakesh, 5IIR programme
