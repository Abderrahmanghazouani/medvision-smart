# MedVision Smart · Tests JMeter

Campagne locale du 27 décembre 2026 sur la branche feature/jmeter-tests, base 303f999.
Le plan reprend le groupe de lecture, le contrôleur de connexion unique et l'extracteur du JMX initial.

## Tests courts et résultats initiaux

Valeurs globales des tableaux de bord JMeter 5.6.3, connexion comprise. Temps en millisecondes.
Le pic est le maximum de allThreads observé dans le JTL. Le débit couvre la fenêtre des échantillons du scénario.

| Scénario | Utilisateurs / pic | Montée (s) | Appels | req/s | Moyenne | Médiane | P95 | P99 | Échecs |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| smoke1 | 1 / 1 | 1 | 4 | 1,53 | 604 | 563 | 1 253 | 1 253 | 25 % |
| p10 | 10 / 10 | 2 | 310 | 73,69 | 94,97 | 83 | 180,70 | 590,34 | 0 % |
| p50 | 50 / 50 | 5 | 1 550 | 192,62 | 148,78 | 121 | 353 | 564,41 | 0 % |
| p100 | 100 / 45 | 10 | 3 100 | 288,40 | 87,65 | 70 | 215 | 344,99 | 0 % |
| p100dense | 100 / 100 | 1 | 3 100 | 362,62 | 231,84 | 148 | 427,75 | 3 023,45 | 0 % |
| segmentation | 1 / 1 | 1 | 2 | 0,46 | 2 030 | 2 030 | 3 250 | 3 250 | 0 % |

**8 066 appels, aucun code HTTP inattendu, un échec de durée (0,0124 %).**
Le smoke a reçu 200 sur les quatre appels. GET segmentations/stats a pris 1 253 ms.
Un démarrage à froid est plausible mais la cause reste à confirmer. Le seuil reste fixé à 1 000 ms.
Les maxima GET des quatre essais de charge sont respectivement de 300, 509, 562 et 623 ms.

Le premier essai à 100 a étalé les départs au point que certains utilisateurs terminaient avant les derniers départs.
Retenir p100dense pour la simultanéité. À ce palier, les P99 GET exams, stats et models sont de
471, 507 et 474 ms. Les connexions ont pris en moyenne 2 312 ms, avec un P95 de 4 413 ms.
Elles expliquent la hausse du P99 global. Pour isoler la cause, mesurer ensuite le CPU d'Auth et les attentes SQL avec des comptes distincts.
La segmentation seule a répondu 201 en 3 250 ms après une connexion de 810 ms. Un seul POST ne permet aucune conclusion sur sa capacité.

## Protocole et limites

- Toutes les requêtes JMeter ciblent http://localhost:8080/api/v1 via HTTPClient4. Les JTL permettent de contrôler les URL.
- Chaque utilisateur virtuel appelle POST /auth/login une fois avec email et motDePasse fournis par propriétés, attend 200 et extrait $.accessToken dans token. Un JWT absent fait échouer la connexion et arrête le fil. Les appels suivants utilisent Authorization: Bearer ${token}.
- Une boucle pour le smoke, dix pour les paliers. Chaque boucle enchaîne GET /exams, GET /segmentations/stats et GET /models sans pause. Chaque lecture exige 200 en 1 000 ms maximum.
- Le groupe séparé de segmentation est inactif par défaut. Pour la campagne, un seul fil, une boucle, un UUID de test explicitement fourni et le modèle unet. POST /segmentations exige 201. Objectifs choisis de 30 s pour le login et la segmentation, délai de connexion de 5 s et délai de réponse de 60 s.
- Le compte RADIOLOGUE temporaire était partagé par les fils, avec un JWT par connexion. Un PNG artificiel 256 × 256, sans donnée patient, a été créé via POST /exams (BUSI, ECHOGRAPHIE, commentaire JMeter synthetic). Le commentaire a été vérifié via GET /exams/{id}. Le compte a été retiré après mesure. L'examen et la segmentation restent dans la base locale.
- Charges brèves en boucle fermée sur une seule machine, sans plateau prolongé. Les pics indiquent les fils actifs, pas le nombre de requêtes simultanément en vol. Les débits ne prédisent pas une capacité de production.

## Environnement et prérequis

Depuis microservices, vérifier docker compose ps et les contrôles Consul avant la charge.
PostgreSQL Docker, RabbitMQ, MinIO et Consul ont été démarrés. Les six services auth-service, api-gateway, exam-image-service, segmentation-service, mask-review-service et ai-inference étaient passing. La Gateway renvoyait UP sur /actuator/health.
Le périmètre testé est le backend, sans navigateur Angular.

Oracle TNSLSNR occupait le port Windows 8080. Jenkins conservait 8081. Les JAR locaux Auth et Gateway ont tourné sous eclipse-temurin:17-jre sur microservices_medvision-net avec Consul sur consul et la base sur postgres:5432/auth_db.
Auth écoutait sur 8181 et AUTH_JWKS_URI valait http://mv-jm-auth:8181/api/v1/auth/jwks dans la Gateway.
Les noms et URL de santé Consul correspondaient aux noms Docker mv-jm-auth et mv-jm-gw.
JMeter 5.6.3 copié depuis Windows a utilisé le même JRE avec -Xmx512m et --network container:mv-jm-gw.
Le localhost des tests désignait donc la Gateway. Les trois conteneurs temporaires ont été retirés.
Aucun volume supprimé. Ne pas lancer la charge Windows tant que le port pointe vers Oracle.

## Rejouer

Depuis microservices/tests/jmeter, dans un environnement où localhost:8080 est bien la Gateway.
Pour une exécution native avec Java 21, utiliser Auth sur 8181 et AUTH_JWKS_URI=http://localhost:8181/api/v1/auth/jwks si les deux services partagent localhost. Adapter aussi le contrôle de santé Consul d'Auth.
Pour Docker, exécuter le client dans le même espace réseau que la Gateway comme décrit ci-dessus.

Préparer un fichier Java Properties protégé hors dépôt avec les deux clés email et motDePasse du compte de test.
Fournir son chemin dans JMETER_PROPERTIES, et celui de JMeter dans JMETER_BIN (sinon jmeter est cherché dans le PATH). Aucun secret en option -J. Employer un dossier de sortie neuf.
Vérifier l'autorisation et le caractère synthétique de l'examen avant de renseigner TEST_EXAM_ID.
Un UUID valide seul ne démontre pas cette autorisation. L'option --exam déclenche une écriture réelle.

~~~powershell
$env:JMETER_BIN = 'C:\Users\HP\tools\apache-jmeter-5.6.3\bin\jmeter.bat'
$jm = $env:JMETER_BIN
Invoke-RestMethod http://localhost:8080/actuator/health
py campagne.py --out reports/rejeu --exam $env:TEST_EXAM_ID --strict
~~~

Omettre --exam et sa valeur pour les lectures seules. Le script Python 3.9+ utilise la bibliothèque standard.
Il exécute les mêmes paramètres que les commandes non GUI de la campagne. Pour rejouer séparément deux scénarios dans un répertoire neuf, utiliser par exemple

~~~powershell
New-Item -ItemType Directory reports/manuel
& $jm -n -t medvision.jmx -q $env:JMETER_PROPERTIES -Jusers=100 -JrampUp=1 -Jloops=10 -JsegUsers=0 -l reports/manuel/charge.jtl -e -o reports/manuel/charge
& $jm -n -t medvision.jmx -q $env:JMETER_PROPERTIES -Jusers=0 -JsegUsers=1 "-JtestExamId=$env:TEST_EXAM_ID" -l reports/manuel/seg.jtl -e -o reports/manuel/seg
~~~

## Rapports et intégration continue

Ouvrir reports/<scénario>/index.html localement. [Mesures par requête](preuves/mesures.csv) et [JTL compressés](preuves/echantillons.zip) sont versionnés.
Pour régénérer les six tableaux de bord sans contacter les services ni fournir d'identifiants, définir $jm comme ci-dessus puis lancer

~~~powershell
Expand-Archive preuves/echantillons.zip reports/relecture
Get-ChildItem reports/relecture/*.jtl | ForEach-Object {
    & $jm -g $_.FullName -o (Join-Path $_.DirectoryName $_.BaseName)
}
py campagne.py --verify --out reports/relecture
~~~

Jenkins peut utiliser un fichier Credentials Binding, un répertoire de build unique et --strict.
Le script contrôle les volumes d'appels, les pics attendus hors essai progressif p100, la destination et les rapports. Le mode strict renvoie un code non nul en cas d'assertion échouée, y compris sur le smoke archivé. Publier les rapports même en cas d'échec.
Garder les réglages CSV JMeter par défaut, sans corps ni en-têtes, sans journalisation DEBUG.
Limiter l'archivage aux résultats vérifiés. Les journaux, propriétés et rapports générés sont ignorés par Git.

Compatibilité vérifiée localement sur les artefacts et le code retour strict. Aucun Jenkinsfile ni sonar-project.properties suivi trouvé. Pas de build Jenkins ou d'analyse SonarQube exécutés. Pour une analyse du dépôt entier, garder les sorties reports et local hors des sources analysées. Le JTL mesure les performances et ne fournit pas de couverture de code. Aucun changement du pipeline.

## Tests prolongés de lecture

Les mesures portent sur les GET démarrés pendant le plateau, hors connexion, montée en charge et stabilisation. Les trois scénarios se succèdent, sans POST de segmentation. Chaque fil se connecte une fois avec le compte RADIOLOGUE de test partagé puis enchaîne les trois GET en boucle, sans pause. Chaque requête passe par la Gateway. Le même environnement Docker que pour les essais courts a été utilisé avec un tas maximal de 768 Mio pour JMeter et 384 Mio pour Auth et la Gateway.

| Fils actifs vérifiés | Rampe | Plateau | GET | GET/s | Moyenne (ms) | P95 (ms) | P99 (ms) | Erreurs |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 10 | 10 s | 120 s | 261 300 | 2 177,50 | 4,92 | 7 | 9 | 0 % |
| 50 | 25 s | 180 s | 517 567 | 2 875,37 | 18,59 | 47 | 65 | 0 % |
| 100 | 50 s | 180 s | 495 687 | 2 753,82 | 39,25 | 115 | 208 | 0 % |

Les 1 274 554 lectures ont toutes renvoyé HTTP 200 en 357 ms ou moins. Les 480 secondes mesurées satisfont les contrôles de présence de chaque fil.

Entre 50 et 100 utilisateurs, le débit recule de 4,2 % et le P99 global passe de 65 à 208 ms. La hausse se concentre sur GET /api/v1/models, dont le temps moyen passe de 40,94 à 102,35 ms. À 100 utilisateurs, son P99 atteint 232 ms, contre 48 ms pour les examens et 46 ms pour les statistiques. Cette route mérite un profilage en priorité. Une seule exécution par niveau sur une machine partagée ne suffit pas à établir la cause du plafonnement.

Les débits des essais courts incluent les connexions et la montée en charge. Leur comparaison directe avec ces plateaux de lecture serait trompeuse.

### Vérification de la charge

Le minuteur JMeter couvre la rampe, 10 s de stabilisation, le plateau demandé et 5 s de marge finale. La fenêtre mesurée commence à l'horodatage du premier échantillon augmenté de la rampe et des 10 s. La borne de fin est exclue. Le contrôle impose une connexion réussie par fil avant la fenêtre. Pour chaque seconde, le minimum et le maximum de grpThreads doivent correspondre à la cible et tous les fils authentifiés doivent avoir démarré au moins un GET. Il s'agit d'utilisateurs virtuels actifs, sans garantie que leurs requêtes soient simultanément en vol.

Le débit est le nombre de GET divisé par la durée exacte du plateau. Moyenne et percentiles utilisent tous les temps elapsed du plateau, y compris les éventuels échecs. Les percentiles correspondent au rang supérieur dans les mesures triées, sans interpolation. Le taux d'erreur compte les échecs JMeter, y compris les dépassements de 1 000 ms. Les rapports HTML englobent aussi les connexions et les phases hors plateau. Leurs statistiques peuvent donc différer du tableau. Les essais préparatoires interrompus sont exclus.

- [Mesures par endpoint](preuves/plateaux/mesures.csv)
- [Utilisateurs actifs et nombre de GET par seconde](preuves/plateaux/activite.csv)
- [Distribution des temps en millisecondes](preuves/plateaux/distribution.csv)

### Rejouer les plateaux

Depuis le dossier JMeter avec la Gateway et les services opérationnels, définir $jm et JMETER_PROPERTIES comme pour les essais courts. Utiliser un nouveau répertoire pour chaque campagne. Le paramètre timed est désactivé par défaut afin de conserver le fonctionnement des tests courts.

~~~powershell
$out = "reports/plateaux-$(Get-Date -Format yyyyMMdd-HHmmss)"
New-Item -ItemType Directory -Path $out -ErrorAction Stop
foreach ($cas in @(@(10,10,120), @(50,25,180), @(100,50,180))) {
    $n, $rampe, $plateau = $cas
    $duree = $rampe + 10 + $plateau + 5
    $src = "$out/u$n"
    & $jm -n -t medvision.jmx -q $env:JMETER_PROPERTIES "-Jusers=$n" "-JrampUp=$rampe" -Jloops=-1 -Jtimed=true "-Jduration=$duree" -JsegUsers=0 -l "$src.jtl" -j "$src.log" -e -o $src
    if ($LASTEXITCODE -ne 0 -or !(Test-Path "$src/index.html")) { throw "Rapport incomplet pour $n" }
}
py plateaux.py $out
~~~

Les rapports locaux de référence sont dans reports/plateaux/u10, u50 et u100 (ouvrir index.html). Les JTL volumineux restent locaux. Pour recalculer les trois CSV à partir de ces JTL, lancer `py plateaux.py` sans argument.
