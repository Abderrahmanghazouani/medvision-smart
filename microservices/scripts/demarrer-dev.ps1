<#
  Démarre l'environnement de développement MedVision Smart (Windows / PowerShell).

  1. Lance l'infrastructure Docker (PostgreSQL, RabbitMQ, MinIO, Consul) - pas les services.
  2. Charge les secrets depuis microservices/.env (jamais écrits dans ce script).
  3. Compile le projet Maven (sans les tests) puis lance chaque service dans sa propre fenêtre.

  Utilisation (depuis le dossier microservices) :
    .\scripts\demarrer-dev.ps1                                  # auth-service, api-gateway, exam-image-service
    .\scripts\demarrer-dev.ps1 -Services exam-image-service     # un seul service
  Arrêter un service : fermer sa fenêtre (ou Ctrl+C dedans).
#>
param(
    [string[]]$Services = @('auth-service', 'api-gateway', 'exam-image-service')
)

$ErrorActionPreference = 'Stop'
# Avec -File, "a,b" arrive comme un seul texte : on découpe sur les virgules.
$Services = $Services | ForEach-Object { $_ -split ',' } | ForEach-Object { $_.Trim() } | Where-Object { $_ }
$racine = Split-Path -Parent $PSScriptRoot          # dossier microservices
Set-Location $racine

# --- Java 21 et Maven (celui fourni avec IntelliJ si mvn n'est pas dans le PATH) ---
if (Test-Path 'C:\Program Files\Java\jdk-21') { $env:JAVA_HOME = 'C:\Program Files\Java\jdk-21' }
$mvn = (Get-Command mvn -ErrorAction SilentlyContinue).Source
if (-not $mvn) {
    $mvn = Get-ChildItem 'C:\Program Files\JetBrains' -Recurse -Filter mvn.cmd -ErrorAction SilentlyContinue |
           Where-Object { $_.FullName -like '*maven3\bin\mvn.cmd' } | Select-Object -First 1 -ExpandProperty FullName
}
if (-not $mvn) { throw "Maven introuvable : installez Maven ou IntelliJ IDEA." }
Write-Host "Maven : $mvn" -ForegroundColor DarkGray

# --- Secrets depuis .env ---
if (-not (Test-Path '.env')) { throw "Fichier .env absent : copiez .env.example en .env et remplissez-le." }
Get-Content '.env' | Where-Object { $_ -match '^\s*[A-Z_]+\s*=' } | ForEach-Object {
    $nom, $valeur = $_ -split '=', 2
    Set-Item -Path "env:$($nom.Trim())" -Value $valeur.Trim()     # Trim : pas d'espaces parasites
}
# Les services lisent DB_USER / DB_PASSWORD ; le .env les nomme POSTGRES_USER / POSTGRES_PASSWORD
$env:DB_USER = $env:POSTGRES_USER
$env:DB_PASSWORD = $env:POSTGRES_PASSWORD

# --- 1. Infrastructure ---
Write-Host "`n[1/3] Infrastructure Docker..." -ForegroundColor Cyan
docker compose up -d postgres rabbitmq minio consul
if ($LASTEXITCODE -ne 0) { throw "docker compose a échoué : Docker Desktop est-il lancé ?" }

# --- 2. Compilation (medvision-proto doit être installé pour les services gRPC) ---
Write-Host "`n[2/3] Compilation Maven (sans les tests)..." -ForegroundColor Cyan
& $mvn -q install -DskipTests
if ($LASTEXITCODE -ne 0) { throw "La compilation Maven a échoué." }

# --- 3. Services : une fenêtre chacun (elles héritent des variables d'environnement) ---
Write-Host "`n[3/3] Lancement des services..." -ForegroundColor Cyan
foreach ($service in $Services) {
    if (-not (Test-Path "$service\pom.xml")) { Write-Warning "Service inconnu : $service"; continue }
    $commande = "`$host.UI.RawUI.WindowTitle = '$service'; & '$mvn' -f '$racine\$service\pom.xml' spring-boot:run"
    Start-Process powershell -ArgumentList '-NoExit', '-Command', $commande
    Write-Host "  - $service : fenêtre ouverte" -ForegroundColor Green
    Start-Sleep -Seconds 3
}

Write-Host "`nVérifiez Consul (services verts) : http://localhost:8500" -ForegroundColor Yellow
Write-Host "Puis lancez le front : cd frontend ; npm start  ->  http://localhost:4200" -ForegroundColor Yellow
