// =====================================================================================
// MedVision Smart : pipeline CI/CD (Jenkins sur Windows, agent local)
//
// Idée générale : tout ce qui est indépendant tourne EN PARALLÈLE.
//   1. Tests et analyses   : Java (JaCoCo) | Angular | Python (ai-inference) | Gitleaks
//   2. SonarCloud          : analyse + attente du Quality Gate (bloque si rouge)
//   3. Sécurité et images  : OWASP Dependency-Check | 1 branche par image (build -> Trivy)
//
// Prérequis sur la machine Jenkins : Git, JDK 21, Maven, Node 22+, Python 3.12, Docker Desktop.
// Identifiants Jenkins (Administrer Jenkins > Credentials, type « Secret text ») :
//   - sonarcloud-token : jeton SonarCloud (My Account > Security)
//   - nvd-api-key      : clé API NVD pour Dependency-Check (gratuite, nvd.nist.gov)
// Aucun secret n'est écrit dans ce fichier.
// =====================================================================================

pipeline {
    agent any

    options {
        timestamps()
        disableConcurrentBuilds()                 // deux builds en même temps se gêneraient (ports, Docker)
        buildDiscarder(logRotator(numToKeepStr: '15'))
        timeout(time: 90, unit: 'MINUTES')        // le 1er Dependency-Check télécharge toute la base NVD
    }

    parameters {
        booleanParam(name: 'ANALYSE_SONAR', defaultValue: true,
                description: 'Analyse SonarCloud + Quality Gate (désactiver l\'« Automatic Analysis » dans SonarCloud)')
        booleanParam(name: 'SECURITE_ET_IMAGES', defaultValue: true,
                description: 'Dependency-Check, construction des images Docker et scan Trivy')
        string(name: 'SEUIL_CVSS', defaultValue: '9',
                description: 'Dependency-Check échoue si une dépendance a une faille de score CVSS >= ce seuil')
    }

    environment {
        // Outils (chemins de ce PC : à adapter si besoin)
        JAVA_HOME  = 'C:\\Program Files\\Java\\jdk-21'
        MAVEN_BIN  = 'C:\\Maven\\apache-maven-3.9.16\\bin'
        PATH       = "${JAVA_HOME}\\bin;${MAVEN_BIN};${env.PATH}"
        PYTHON     = 'py -3.12'
        // Les dépendances Python (torch…) sont lourdes : environnement virtuel gardé entre les builds
        VENV_IA    = 'C:\\ProgramData\\Jenkins\\cache\\venv-ai-inference'
        TAG        = "${env.BUILD_NUMBER}"
        DOCKER_BUILDKIT = '1'
    }

    stages {

        // ---------------------------------------------------------------------------
        stage('1. Tests et analyses') {
            parallel {

                stage('Backend Java') {
                    steps {
                        // prepare-agent / report passés en ligne de commande : couverture JaCoCo
                        // pour TOUS les modules, même ceux qui n'ont pas le plugin dans leur pom.
                        bat 'mvn -B -f microservices\\pom.xml org.jacoco:jacoco-maven-plugin:0.8.12:prepare-agent verify org.jacoco:jacoco-maven-plugin:0.8.12:report'
                    }
                    post {
                        always {
                            junit allowEmptyResults: true, testResults: 'microservices/**/target/surefire-reports/*.xml'
                            archiveArtifacts allowEmptyArchive: true, artifacts: 'microservices/**/target/site/jacoco/jacoco.xml'
                        }
                    }
                }

                stage('Frontend Angular') {
                    steps {
                        dir('microservices/frontend') {
                            bat 'npm ci --no-audit --no-fund'
                            bat 'npx ng test --watch=false'
                            bat 'npx ng build --configuration production'
                        }
                    }
                }

                stage('IA Python') {
                    steps {
                        dir('microservices/ai-inference') {
                            bat """
                                if not exist "%VENV_IA%\\Scripts\\python.exe" %PYTHON% -m venv "%VENV_IA%"
                                "%VENV_IA%\\Scripts\\python.exe" -m pip install -q -r requirements.txt pytest
                                "%VENV_IA%\\Scripts\\python.exe" -m pytest -m "not integration" --junitxml=pytest-report.xml
                            """
                        }
                    }
                    post {
                        always {
                            junit allowEmptyResults: true, testResults: 'microservices/ai-inference/pytest-report.xml'
                        }
                    }
                }

                stage('Gitleaks (secrets)') {
                    steps {
                        // Cherche des mots de passe, clés ou jetons dans le code ET l'historique Git.
                        // --redact : le rapport ne recopie jamais la valeur trouvée.
                        bat 'docker run --rm -v "%WORKSPACE%:/repo" zricethezav/gitleaks:latest detect --source /repo --no-banner --redact --report-format json --report-path /repo/gitleaks-report.json'
                    }
                    post {
                        always {
                            archiveArtifacts allowEmptyArchive: true, artifacts: 'gitleaks-report.json'
                        }
                    }
                }
            }
        }

        // ---------------------------------------------------------------------------
        stage('2. SonarCloud (Quality Gate)') {
            when { expression { params.ANALYSE_SONAR } }
            steps {
                withCredentials([string(credentialsId: 'sonarcloud-token', variable: 'SONAR_TOKEN')]) {
                    // sonar.qualitygate.wait=true : le scanner attend le verdict et échoue si le Quality Gate est rouge.
                    bat 'docker run --rm -e SONAR_TOKEN -v "%WORKSPACE%:/usr/src" sonarsource/sonar-scanner-cli -Dsonar.qualitygate.wait=true -Dsonar.qualitygate.timeout=600'
                }
            }
        }

        // ---------------------------------------------------------------------------
        stage('3. Sécurité et images') {
            when { expression { params.SECURITE_ET_IMAGES } }
            parallel {

                stage('OWASP Dependency-Check') {
                    steps {
                        withCredentials([string(credentialsId: 'nvd-api-key', variable: 'NVD_API_KEY')]) {
                            // Le volume dc-data garde la base NVD : seul le 1er lancement est long.
                            bat 'docker run --rm -e NVD_API_KEY -v dc-data:/usr/share/dependency-check/data -v "%WORKSPACE%:/src" owasp/dependency-check:latest --scan /src/microservices --exclude "**/node_modules/**" --exclude "**/.venv/**" --project medvision-smart --disableAssembly --disableNodeAudit --disableYarnAudit --disablePnpmAudit --format HTML --format JSON --out /src/dependency-check-report --nvdApiKey %NVD_API_KEY% --failOnCVSS %SEUIL_CVSS%'
                        }
                    }
                    post {
                        always {
                            archiveArtifacts allowEmptyArchive: true, artifacts: 'dependency-check-report/**'
                        }
                    }
                }

                stage('Image auth-service')         { steps { script { imageEtTrivy('auth-service') } } }
                stage('Image api-gateway')          { steps { script { imageEtTrivy('api-gateway') } } }
                stage('Image exam-image-service')   { steps { script { imageEtTrivy('exam-image-service') } } }
                stage('Image segmentation-service') { steps { script { imageEtTrivy('segmentation-service') } } }
                stage('Image mask-review-service')  { steps { script { imageEtTrivy('mask-review-service') } } }
                stage('Image ai-inference') {
                    steps {
                        script {
                            // Contexte = racine du dépôt (le Dockerfile copie aussi deep-learning/models.py)
                            imageEtTrivy('ai-inference', '-f microservices\\ai-inference\\Dockerfile .')
                        }
                    }
                }
                stage('Image frontend') {
                    steps { script { imageEtTrivy('frontend', 'microservices\\frontend') } }
                }
            }
        }
    }

    post {
        always {
            archiveArtifacts allowEmptyArchive: true, artifacts: 'trivy-*.txt'
        }
        success { echo 'Pipeline vert : tests, Quality Gate et contrôles de sécurité OK.' }
        failure { echo 'Pipeline rouge : ouvrez l\'étape en échec dans « Pipeline Graph View ».' }
    }
}

/**
 * Construit l'image medvision/<nom>:<n° de build> puis la scanne avec Trivy.
 * Trivy échoue seulement sur une faille CRITICAL qui a déjà un correctif (--ignore-unfixed) ;
 * les HIGH sont listées dans le rapport archivé.
 * @param contexte arguments de « docker build » après -t (par défaut : Dockerfile du service, contexte microservices/)
 */
def imageEtTrivy(String nom, String contexte = null) {
    String args = contexte ?: "-f microservices\\${nom}\\Dockerfile microservices"
    bat "docker build -t medvision/${nom}:%TAG% -t medvision/${nom}:latest ${args}"
    bat "docker run --rm -v //var/run/docker.sock:/var/run/docker.sock -v trivy-cache:/root/.cache/ aquasec/trivy:latest image --scanners vuln --severity HIGH,CRITICAL --ignore-unfixed --no-progress medvision/${nom}:%TAG% > trivy-${nom}.txt"
    bat "docker run --rm -v //var/run/docker.sock:/var/run/docker.sock -v trivy-cache:/root/.cache/ aquasec/trivy:latest image --scanners vuln --severity CRITICAL --ignore-unfixed --exit-code 1 --quiet medvision/${nom}:%TAG%"
}
