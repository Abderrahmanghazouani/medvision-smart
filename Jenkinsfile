// =====================================================================================
// MedVision Smart : pipeline CI/CD (Jenkins sur Windows, agent local)
//
// Même forme que l'exemple du cours (EduPath-MS) : une branche PARALLÈLE par microservice,
// chacune construit, teste, emballe (image Docker + scan Trivy) puis déploie son service.
//
//   Checkout -> Préparation -> Gitleaks -> Start Infrastructure
//     -> Backend Microservices (6 branches parallèles : Build & Tests -> Image + Trivy -> Deploy)
//     -> Qualité et sécurité (SonarCloud ‖ OWASP Dependency-Check)
//     -> Client Application (Build Angular -> Image + Trivy -> Deploy)
//     -> Final Verification (santé des services via Consul et la Gateway)
//
// Prérequis machine : Git, JDK 21, Maven, Node 22+, Python 3.12, Docker Desktop.
// Identifiants Jenkins (Administrer Jenkins > Credentials) :
//   - medvision-env    (Secret file) : le fichier microservices/.env (mots de passe Postgres, RabbitMQ, MinIO, admin)
//   - sonarcloud-token (Secret text) : jeton SonarCloud
//   - nvd-api-key      (Secret text) : clé API NVD pour Dependency-Check
// Aucun secret n'est écrit dans ce fichier.
//
// ⚠️ Le déploiement utilise les ports 8080-8084 et 8000 : arrêter les services lancés
//    depuis IntelliJ / demarrer-dev.ps1 avant un build complet (ou décocher DEPLOYER).
// =====================================================================================

pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()
        buildDiscarder(logRotator(numToKeepStr: '15'))
        timeout(time: 180, unit: 'MINUTES')       // Dependency-Check seul peut durer ~1 h (mise a jour NVD)
    }

    parameters {
        booleanParam(name: 'MAJ_NVD', defaultValue: false, description: 'Mettre a jour la base NVD de Dependency-Check (long : ~1 h ; sinon scan avec la base locale)')
        booleanParam(name: 'DEPLOYER', defaultValue: true,
                description: 'Déployer les services avec Docker Compose (arrêter d\'abord les services lancés depuis l\'IDE)')
        booleanParam(name: 'ANALYSE_SONAR', defaultValue: true,
                description: 'Analyse SonarCloud + Quality Gate (désactiver l\'« Automatic Analysis » dans SonarCloud)')
        booleanParam(name: 'DEPENDENCY_CHECK', defaultValue: true,
                description: 'OWASP Dependency-Check (long au 1er lancement : téléchargement de la base NVD)')
        booleanParam(name: 'GITLEAKS_HISTORIQUE_COMPLET', defaultValue: false,
                description: 'Gitleaks sur tout l\'historique Git (sinon : les 30 derniers commits, plus rapide)')
        string(name: 'SEUIL_CVSS', defaultValue: '9',
                description: 'Dependency-Check échoue si une faille a un score CVSS >= ce seuil')
    }

    environment {
        JAVA_HOME  = 'C:\\Program Files\\Java\\jdk-21'
        MAVEN_BIN  = 'C:\\Maven\\apache-maven-3.9.16\\bin'
        PATH       = "${JAVA_HOME}\\bin;${MAVEN_BIN};${env.PATH}"
        // Chemin complet : le lanceur « py » est installé pour l'utilisateur, le service Jenkins (LocalSystem) ne le voit pas
        PYTHON     = 'C:\\Users\\HP\\AppData\\Local\\Programs\\Python\\Python312\\python.exe'
        VENV_IA    = 'C:\\ProgramData\\Jenkins\\cache\\venv-ai-inference'
        // Poids des modèles (hors Git) montés dans le conteneur ai-inference
        MODEL_WEIGHTS_DIR = 'C:\\Users\\HP\\Desktop\\medvision-smart\\poids_v2_fp16'
        DOCKER_BUILDKIT = '1'
        MVN        = 'mvn -B -f microservices\\pom.xml -Daether.transport.http.retryHandler.count=5'
        JACOCO     = 'org.jacoco:jacoco-maven-plugin:0.8.12'
    }

    stages {

        // ---------------------------------------------------------------------------
        stage('Préparation') {
            steps {
                // Le .env (secrets) n'est pas dans Git : Jenkins le fournit le temps du build.
                withCredentials([file(credentialsId: 'medvision-env', variable: 'ENV_FILE')]) {
                    bat 'copy /Y "%ENV_FILE%" microservices\\.env > nul'
                }
                // Pom parent + contrat gRPC installés UNE fois : les branches parallèles s'en servent
                // sans recompiler medvision-proto en même temps (sinon conflits dans target/).
                bat '%MVN% -q -N install'
                bat '%MVN% -q -pl medvision-proto install -DskipTests'
                                bat 'docker run --rm -v trivy-cache:/root/.cache/ aquasec/trivy:latest image --download-db-only --no-progress'
                                bat 'docker run --rm -v trivy-cache:/root/.cache/ aquasec/trivy:latest image --download-java-db-only --no-progress'
            }
        }

        stage('Gitleaks (secrets)') {
            steps {
                script {
                    String historique = params.GITLEAKS_HISTORIQUE_COMPLET ? '' : '--log-opts="--max-count=30"'
                    // --redact : le rapport ne recopie jamais la valeur trouvée.
                    bat "docker run --rm -v \"%WORKSPACE%:/repo\" zricethezav/gitleaks:latest detect --source /repo ${historique} --no-banner --redact --report-format json --report-path /repo/gitleaks-report.json"
                }
            }
        }

        stage('Start Infrastructure') {
            steps {
                dir('microservices') {
                    bat 'docker compose up -d --wait postgres rabbitmq minio consul'
                }
            }
        }

        // ---------------------------------------------------------------------------
        stage('Backend Microservices') {
            parallel {
                stage('auth-service') {
                    stages {
                        stage('Build Auth')  { steps { script { buildJava('auth-service') } } }
                        stage('Image Auth')  { steps { script { imageEtTrivy('auth-service') } } }
                        stage('Deploy Auth') {
                            when { expression { params.DEPLOYER } }
                            steps { script { deployer('auth-service') } }
                        }
                    }
                }
                stage('api-gateway') {
                    stages {
                        stage('Build Gateway')  { steps { script { buildJava('api-gateway') } } }
                        stage('Image Gateway')  { steps { script { imageEtTrivy('api-gateway') } } }
                        stage('Deploy Gateway') {
                            when { expression { params.DEPLOYER } }
                            steps { script { deployer('api-gateway') } }
                        }
                    }
                }
                stage('exam-image-service') {
                    stages {
                        stage('Build Exam')  { steps { lock('testcontainers') { script { buildJava('exam-image-service') } } } }   // un seul module Testcontainers a la fois
                        stage('Image Exam')  { steps { script { imageEtTrivy('exam-image-service') } } }
                        stage('Deploy Exam') {
                            when { expression { params.DEPLOYER } }
                            steps { script { deployer('exam-image-service') } }
                        }
                    }
                }
                stage('segmentation-service') {
                    stages {
                        stage('Build Segmentation')  { steps { script { buildJava('segmentation-service') } } }
                        stage('Image Segmentation')  { steps { script { imageEtTrivy('segmentation-service') } } }
                        stage('Deploy Segmentation') {
                            when { expression { params.DEPLOYER } }
                            steps { script { deployer('segmentation-service') } }
                        }
                    }
                }
                stage('mask-review-service') {
                    stages {
                        stage('Build Review')  { steps { lock('testcontainers') { script { buildJava('mask-review-service') } } } }   // un seul module Testcontainers a la fois
                        stage('Image Review')  { steps { script { imageEtTrivy('mask-review-service') } } }
                        stage('Deploy Review') {
                            when { expression { params.DEPLOYER } }
                            steps { script { deployer('mask-review-service') } }
                        }
                    }
                }
                stage('ai-inference') {
                    stages {
                        stage('Tests IA') {
                            steps {
                                dir('microservices/ai-inference') {
                                    bat """
                                        if not exist "%VENV_IA%\\Scripts\\python.exe" "%PYTHON%" -m venv "%VENV_IA%" || exit /b 1
                                        "%VENV_IA%\\Scripts\\python.exe" -m pip install -q --timeout 120 --retries 5 -r requirements.txt pytest || exit /b 1
                                        "%VENV_IA%\\Scripts\\python.exe" -m pytest -m "not integration" --junitxml=pytest-report.xml
                                    """
                                }
                            }
                        }
                        stage('Image IA')  { steps { script { imageEtTrivy('ai-inference') } } }
                        stage('Deploy IA') {
                            when { expression { params.DEPLOYER } }
                            steps { script { deployer('ai-inference') } }
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------------------------
        stage('Qualité et sécurité') {
            parallel {
                stage('SonarCloud (Quality Gate)') {
                    when { expression { params.ANALYSE_SONAR } }
                    steps {
                        withCredentials([string(credentialsId: 'sonarcloud-token', variable: 'SONAR_TOKEN')]) {
                            // sonar.qualitygate.wait=true : échoue si le Quality Gate est rouge.
                            bat 'docker run --rm -e SONAR_TOKEN -v "%WORKSPACE%:/usr/src" sonarsource/sonar-scanner-cli -Dsonar.qualitygate.wait=true -Dsonar.qualitygate.timeout=600'
                        }
                    }
                }
                stage('OWASP Dependency-Check') {
                    when { expression { params.DEPENDENCY_CHECK } }
                    steps {
                        withCredentials([string(credentialsId: 'nvd-api-key', variable: 'NVD_API_KEY')]) {
                            // Le volume dc-data garde la base NVD : seul le 1er lancement est long.
                            catchError(buildResult: 'UNSTABLE', stageResult: 'UNSTABLE', message: 'CVE >= SEUIL_CVSS : voir dependency-check-report') {   // jaune au lieu de bloquer (comme Trivy)
                            bat 'docker run --rm -e NVD_API_KEY -v dc-data:/usr/share/dependency-check/data -v "%WORKSPACE%:/src" owasp/dependency-check:latest --scan /src/microservices --exclude "**/node_modules/**" --exclude "**/.venv/**" --project medvision-smart --disableAssembly --disableNodeAudit --disableYarnAudit --disablePnpmAudit --format HTML --format JSON --out /src/dependency-check-report ' + (params.MAJ_NVD ? '--nvdApiKey %NVD_API_KEY% --nvdApiResultsPerPage 500' : '--noupdate') + ' --failOnCVSS %SEUIL_CVSS%'
                        }
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------------------------
        stage('Client Application') {
            stages {
                stage('Build Frontend') {
                    steps {
                        dir('microservices/frontend') {
                            bat 'npm ci --no-audit --no-fund'
                            bat 'npx ng test --watch=false'
                            bat 'npx ng build --configuration production'
                        }
                    }
                }
                stage('Image Frontend')  { steps { script { imageEtTrivy('frontend') } } }
                stage('Deploy Frontend') {
                    when { expression { params.DEPLOYER } }
                    steps { script { deployer('frontend') } }
                }
            }
        }

        // ---------------------------------------------------------------------------
        stage('Final Verification') {
            when { expression { params.DEPLOYER } }
            steps {
                // Attend que chaque service soit « passing » dans Consul, puis teste la Gateway et le front.
                bat 'powershell -NoProfile -ExecutionPolicy Bypass -File microservices\\scripts\\verifier-deploiement.ps1'
            }
        }
    }

    post {
        always {
            junit allowEmptyResults: true, testResults: 'microservices/**/target/surefire-reports/*.xml, microservices/ai-inference/pytest-report.xml'
            archiveArtifacts allowEmptyArchive: true,
                    artifacts: 'gitleaks-report.json, trivy-*.txt, dependency-check-report/**, microservices/**/target/site/jacoco/jacoco.xml'
            bat 'if exist microservices\\.env del /Q microservices\\.env'   // le fichier de secrets ne reste pas sur le disque
        }
        success { echo 'Pipeline vert : tests, sécurité, déploiement et vérification OK.' }
        failure { echo 'Pipeline rouge : ouvrez l\'étape en échec dans « Pipeline Graph View ».' }
    }
}

// ----------------------------------- fonctions -----------------------------------

/** Tests + couverture JaCoCo d'un module Java (le parent et medvision-proto sont déjà installés). */
def buildJava(String module) {
    bat "%MVN% -pl ${module} %JACOCO%:prepare-agent verify %JACOCO%:report"
}

/**
 * Emballe le service dans son image puis la scanne avec Trivy.
 * Services Java : le .jar vient de l'étape Build (pas de recompilation Maven dans Docker).
 * ai-inference et frontend : leur propre Dockerfile, via Docker Compose.
 * Trivy échoue seulement sur une faille CRITICAL déjà corrigée en amont (--ignore-unfixed) ;
 * les HIGH sont listées dans le rapport archivé trivy-<service>.txt.
 */
def imageEtTrivy(String service) {
    if (service in ['ai-inference', 'frontend']) {
        dir('microservices') {
            bat "docker compose build ${service}"
        }
    } else {
        bat "docker build -f microservices\\docker\\Dockerfile.jar -t medvision/${service}:latest -t medvision/${service}:%BUILD_NUMBER% microservices\\${service}"
    }
         String trivy = 'docker run --rm -v //var/run/docker.sock:/var/run/docker.sock -v trivy-cache:/root/.cache/ -v "%WORKSPACE%:/src" aquasec/trivy:latest image --scanners vuln --ignore-unfixed --ignorefile /src/.trivyignore --skip-db-update --skip-java-db-update --cache-backend memory --timeout 20m'   // .trivyignore : CVE acceptees et justifiees
    bat "${trivy} --severity HIGH,CRITICAL --no-progress medvision/${service}:latest > trivy-${service}.txt"
    catchError(buildResult: 'UNSTABLE', stageResult: 'UNSTABLE', message: "Failles CRITICAL dans medvision/${service} : voir trivy-${service}.txt") { bat "${trivy} --severity CRITICAL --exit-code 1 --quiet medvision/${service}:latest" }   // UNSTABLE (jaune) au lieu de bloquer
}

/** (Re)démarre un seul service, sans toucher aux autres (--no-deps). */
def deployer(String service) {
    dir('microservices') {
        bat "docker compose up -d --no-deps ${service}"
    }
}
