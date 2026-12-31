# MS6 – UniLearn AI

Microservice FastAPI de recommandations et de personnalisation pour UniLearn. Les profils d’apprentissage (intérêts, objectifs et préférences) sont isolés par sujet Keycloak ; les recommandations utilisent les cours publiés de MS1 et expliquent les correspondances avec le profil.

## Prérequis

- Python 3.12
- Docker Desktop et Docker Compose (pour PostgreSQL et le Keycloak de développement)

## Installation locale (PowerShell)

Depuis ce dossier :

```powershell
py -3.12 -m venv .venv
.\.venv\Scripts\Activate.ps1
$env:TEMP = Join-Path $env:LOCALAPPDATA "Temp"
$env:TMP = $env:TEMP
python -m pip install --upgrade pip
python -m pip install -e ".[dev]"
```

Configure les variables MS6 dans l’environnement local. `.env.example` fournit des placeholders ; remplace le mot de passe par une valeur locale avant de lancer PostgreSQL. Ne commite jamais `.env`.

| Variable | Défaut |
|---|---|
| `MS6_APP_NAME` | `UniLearn AI` |
| `MS6_HOST` | `127.0.0.1` |
| `MS6_PORT` | `8086` |
| `MS6_ENVIRONMENT` | `production` |
| `MS6_DEMO_MODE` | `false` |
| `MS6_DB_HOST` | `localhost` |
| `MS6_DB_PORT` | `5433` (port hôte local) |
| `MS6_DB_NAME` | `unilearn_ms6` |
| `MS6_DB_USER` | `unilearn_ms6` |
| `MS6_DB_PASSWORD` | Requis ; aucun défaut dans le code |
| `MS6_DB_CONNECT_TIMEOUT_SECONDS` | `5` (1–30 secondes) |
| `MS6_POSTGRES_PORT` | `5433` (port hôte publié par Compose) |
| `MS6_EUREKA_SERVER_URL` | Vide ; Eureka désactivé si non configuré |
| `MS6_MS1_REQUEST_TIMEOUT_SECONDS` | `5` (positive, maximum 30 secondes) |
| `MS6_RABBITMQ_HOST` | Vide hors Compose ; RabbitMQ désactivé si non configuré |
| `MS6_RABBITMQ_PASSWORD` | Requis si RabbitMQ est activé |

Le conteneur PostgreSQL conserve son port interne standard `5432`; Compose publie par défaut le port hôte `5433` pour éviter la collision avec d’autres instances PostgreSQL. La base et le volume MS6 sont distincts de MySQL/MS1.

Depuis la racine du dépôt, crée le fichier local et remplace les mots de passe placeholders :

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
```

Après avoir modifié `.env`, démarre le Keycloak local, PostgreSQL et l’API :

```powershell
docker compose up --build -d keycloak postgres-ms6 rabbitmq-ms6 ms6-ai
docker compose ps keycloak postgres-ms6 rabbitmq-ms6 ms6-ai
```

Pour démarrer l’API dans Compose, l’image applique les migrations puis lance le serveur sur le port 8086. Le realm `unilearn` est importé au premier démarrage Keycloak. Il contient uniquement deux étudiants synthétiques (`demo-student-1` et `demo-student-2`) pour vérifier l’isolation des profils. Aucun mot de passe étudiant n’est enregistré dans le dépôt ; définissez des mots de passe locaux pour ces utilisateurs dans la console d’administration Keycloak avant de demander un jeton. Le compte administrateur initial est configuré par `KEYCLOAK_ADMIN_USERNAME` et `KEYCLOAK_ADMIN_PASSWORD` dans `.env`.

`MS6_KEYCLOAK_ISSUER_URI` doit correspondre à l’émetteur public des jetons (`http://localhost:8180/realms/unilearn` par défaut). Dans Compose, MS6 récupère les clés publiques via `http://keycloak:8080/...`; la variable `MS6_KEYCLOAK_JWK_SET_URI` permet de remplacer cette adresse si nécessaire. Le mode `start-dev` et les comptes ci-dessus sont réservés au développement local.

Pour démarrer l’API directement sur l’hôte, depuis ce dossier :

```powershell
$env:MS6_HOST = "127.0.0.1"
$env:MS6_PORT = "8086"
$env:MS6_DB_HOST = "localhost"
$env:MS6_DB_PORT = "5433"
# Le fichier .env à la racine est chargé automatiquement par les paramètres MS6.
python -m alembic upgrade head
python -m app.main
```

Vérifie l’état du service sur <http://127.0.0.1:8086/health>. La réponse attendue est `{"status":"ok"}`.

## Health checks

`GET /health` vérifie que le processus API répond et retourne `{"status":"ok"}`. `GET /health/ready` vérifie PostgreSQL avec un `SELECT 1` et RabbitMQ lorsque celui-ci est configuré. Si une dépendance requise est indisponible ou si `MS6_DB_PASSWORD` manque, la route retourne HTTP 503 sans exposer les détails de connexion. Le délai de connexion PostgreSQL est borné par `MS6_DB_CONNECT_TIMEOUT_SECONDS`.

## Profils et recommandations

Hors mode démo, toutes les routes personnalisées exigent un bearer JWT Keycloak valide avec le rôle `STUDENT` ou `ADMIN`. MS6 vérifie la signature RS256 et l’émetteur ; les paramètres `MS6_KEYCLOAK_ISSUER_URI` et `MS6_KEYCLOAK_JWK_SET_URI` configurent cette validation.

- `GET /api/v1/profile/me` consulte le profil de l’utilisateur authentifié.
- `PUT /api/v1/profile/me` crée ou met à jour ses intérêts, objectifs et préférences d’apprentissage (jusqu’à 30 intérêts et 20 objectifs/préférences).
- `DELETE /api/v1/profile/me` supprime son profil enregistré.
- `GET /api/v1/recommendations/courses?limit=10` récupère les cours `PUBLISHED` et les inscriptions de MS1 en transmettant le même bearer, exclut les cours déjà suivis, interroge MS2 (`GET /api/quizzes/insights/me`) pour les cours à réviser (`review_items`), puis renvoie les cours correspondants triés par score et avec une explication.
- `POST /api/v1/assistant/chat` reçoit `course_id`, `question` et un historique facultatif. L’API récupère les leçons autorisées de MS1 et les agrégats de quiz MS2 (`GET /api/quizzes/insights/me?courseId=...`) pour ajouter un `study_guidance` ciblé, puis répond avec le LLM OpenAI-compatible configuré en validant les références citées. Sans endpoint LLM ou en cas d’échec, elle revient aux extraits cités (`/ask` reste un alias).
- `POST /api/v1/analysis/results` calcule une moyenne, une médiane et un écart entre le résultat le plus ancien et le plus récent, puis persiste l’entrée et le résultat.
- `POST /api/v1/analysis/failure-risk` calcule et persiste un indicateur heuristique à partir des notes, de la progression et des évaluations manquées.
- `GET /api/v1/analysis/history?analysis_type=performance&limit=20&offset=0` liste l’historique de l’étudiant; `GET /api/v1/analysis/history/{id}` récupère un enregistrement avec son entrée, son résultat et sa provenance.
- `GET /api/v1/learning-paths/preview?limit=10` ordonne les cours recommandés par pertinence aux intérêts, objectifs et préférences.
- `POST /api/v1/learning-paths` génère et sauvegarde un parcours à partir du profil et du catalogue publié MS1; `GET /api/v1/learning-paths` et `GET /api/v1/learning-paths/{id}` consultent les parcours sauvegardés.
- `PATCH /api/v1/learning-paths/{id}/steps/{step_id}` met à jour la progression et le statut du parcours; `DELETE /api/v1/learning-paths/{id}` supprime le parcours et ses étapes.

Le classement et le parcours sont transparents ; les prérequis restent indisponibles, car MS1 ne fournit pas ces données, et ne sont donc pas inventés. Les objectifs d’étape correspondent aux termes du profil réellement associés au cours. Configure `MS6_LLM_BASE_URL` et `MS6_LLM_MODEL` pour activer la génération; `MS6_LLM_API_KEY` est optionnelle selon le fournisseur. Sans LLM, l’assistant renvoie des extraits cités. L’analyse et le risque utilisent des notes soumises par l’étudiant et sont persistés avec une provenance `student_submitted_unverified`; MS6 ne les vérifie pas auprès de MS2 et ne les considère pas comme source de vérité. Le risque est un indicateur explicable, non une probabilité calibrée ni une décision académique; règle les seuils `MS6_RISK_*` avant usage institutionnel. MS6 ne lit jamais la base de MS1. Configure `MS6_MS1_COURSES_URL` si MS1 n’est pas à l’adresse locale par défaut.

## Démonstration Swagger locale

Pour une présentation sans Keycloak, MS1 ni PostgreSQL, active le mode démo avec des données entièrement synthétiques. Le mode démo utilise SQLite en mémoire et est désactivé par défaut. Toutes les routes métier restent protégées par JWT hors mode démo; Swagger expose le bouton `Authorize` pour les tester avec un jeton Keycloak.

```powershell
$env:MS6_ENVIRONMENT = "development"
$env:MS6_DEMO_MODE = "true"
$env:MS6_DEMO_DATABASE_URL = "sqlite+pysqlite:///:memory:"
$env:MS6_HOST = "127.0.0.1"
$env:MS6_PORT = "8086"
python -m app.main
```

Ouvre <http://127.0.0.1:8086/docs>. Le profil synthétique `demo-student-001`, les cours et les leçons sont chargés automatiquement au démarrage. MS6 refuse le mode démo sauf si `MS6_ENVIRONMENT=development`; Compose utilise `production` par défaut. Un jeton fourni en mode démo n'est pas utilisé : toutes les requêtes sont limitées à l'étudiant et au catalogue synthétiques. Les routes de modification du profil répondent `403` en mode démo, l'assistant n'appelle aucun LLM externe et la base démo doit rester SQLite en mémoire (les fichiers SQLite sont refusés).

## Eureka et API Gateway

L'inscription Eureka est facultative et désactivée si `MS6_EUREKA_SERVER_URL` est vide. Si une URL est configurée, MS6 s'inscrit au démarrage et échoue explicitement si Eureka est indisponible ; démarre donc Eureka avant MS6. En lancement local, configure les variables suivantes :

```powershell
$env:MS6_EUREKA_SERVER_URL = "http://127.0.0.1:8761/eureka/"
$env:MS6_EUREKA_INSTANCE_HOST = "127.0.0.1"
$env:MS6_EUREKA_INSTANCE_PORT = "8086"
```

Pour MS6 lancé avec Docker Compose et Eureka/Gateway lancés sur la machine hôte, utilise `http://host.docker.internal:8761/eureka/` comme URL Eureka. Enregistre l'hôte `127.0.0.1` et le port publié (par défaut `8086`) pour que le Gateway local puisse joindre le conteneur. Ces variables PowerShell sont transmises à Compose sans modifier `.env` :

```powershell
$env:MS6_EUREKA_SERVER_URL = "http://host.docker.internal:8761/eureka/"
$env:MS6_EUREKA_INSTANCE_HOST = "127.0.0.1"
$env:MS6_EUREKA_INSTANCE_PORT = "8086"
```

Le Gateway découvre le service `MS6-AI`. La route publique `/api/ai/v1/**` est réécrite en `/api/v1/**`, et `/api/ai/health` ainsi que `/api/ai/health/ready` sont envoyées aux contrôles de santé MS6. Swagger reste disponible directement sur `http://127.0.0.1:8086/docs` et est aussi exposé via le Gateway à `http://127.0.0.1:8080/api/ai/v1/docs`; ce second schéma adapte les chemins de requête au préfixe public `/api/ai`. Vérifie l'inscription dans le tableau de bord Eureka (`http://127.0.0.1:8761`) et teste le routage, par exemple `GET /api/ai/health` via le port réellement utilisé par le Gateway. Une réponse santé du Gateway ne prouve pas à elle seule que MS6 est enregistré ni que la route API fonctionne.

## Communication synchrone et asynchrone (devoir)

Les appels synchrones MS6 → MS1 utilisent les contrats REST déjà consommés par les recommandations et l’assistant : cours publiés, inscriptions de l’étudiant et chapitres/leçons. Le bearer de l’étudiant est transmis aux appels protégés; le délai HTTP est configurable par `MS6_MS1_REQUEST_TIMEOUT_SECONDS` (5 secondes par défaut). Si `MS6_EUREKA_SERVER_URL` est défini, MS6 résout les instances `UP` du service `MS1-COURSES` avec un délai de découverte par défaut de 1 seconde. Si la découverte échoue, le client utilise l’URL explicite `MS6_MS1_COURSES_URL`; une erreur de connexion, un statut HTTP en erreur, un JSON invalide ou une réponse incompatible reste une erreur amont HTTP 502, sans réponse métier synthétique. Pour MS6 dans Docker et MS1 démarré sur l’hôte Windows, configure `http://host.docker.internal:8081/api/courses`; `localhost` depuis le conteneur désigne MS6 lui-même. Pour MS6 démarré directement sur l’hôte, `http://localhost:8081/api/courses` reste le défaut local.

Pour le traitement asynchrone, MS6 expose cinq flux bâtis sur les analyses existantes :

- `POST /api/v1/analysis/tasks/performance` — synthèse des notes.
- `POST /api/v1/analysis/tasks/failure-risk` — indicateur heuristique de risque.
- `POST /api/v1/analysis/tasks/comprehensive` — exécution des deux analyses ensemble.
- `POST /api/v1/analysis/tasks/course-progress` — priorisation des cours à réviser à partir des inscriptions MS1 et des insights MS2.
- `POST /api/v1/analysis/tasks/study-plan` — plan d’étude ciblé à partir du contenu MS1 et des sujets faibles MS2.

Avant de persister ou publier une tâche, MS6 vérifie auprès de MS1 que les cours référencés font partie des inscriptions de l’étudiant ; une indisponibilité MS1 renvoie `502` sans mise en file. Chaque soumission validée est persistée dans `async_analysis_tasks` avant publication et répond `202 Accepted` avec une URL `Location`. `GET /api/v1/analysis/tasks/{task_id}` permet à l’étudiant propriétaire de consulter l’état et le résultat. Les messages versionnés transportent l’identifiant, le type et le sujet; la charge de travail reste persistée en PostgreSQL. L’échange direct durable `unilearn.ms6.tasks` alimente `unilearn.ms6.analysis.tasks`; les échecs transitoires passent par une file de retry à TTL, puis les messages invalides ou épuisés vont vers la DLQ `unilearn.ms6.analysis.tasks.dlq`. Le consommateur acquitte après traitement; les tâches terminées ignorent les livraisons dupliquées.

Configuration locale RabbitMQ : définir un mot de passe de développement dans `.env` (ne pas le committer), puis lancer les services comme indiqué ci-dessus. Les ports hôte AMQP et management sont configurables avec `RABBITMQ_PORT` (5672) et `RABBITMQ_MANAGEMENT_PORT` (15672), tous deux publiés uniquement sur `127.0.0.1`. Les tentatives et le délai de retry sont configurables par `MS6_RABBITMQ_MAX_ATTEMPTS` et `MS6_RABBITMQ_RETRY_DELAY_MS` (1000 ms par défaut).

Exemple de vérification après démarrage de l’infrastructure; fournir un jeton Keycloak étudiant local dans `$env:MS6_ACCESS_TOKEN` :

```powershell
$headers = @{ Authorization = "Bearer $env:MS6_ACCESS_TOKEN" }
$body = @{
    results = @(
        @{ course_id = 101; course_title = "Statistics"; assessment_id = "quiz-1"; score_percent = 64; completed_at = "2026-10-05T10:00:00Z" },
        @{ course_id = 101; course_title = "Statistics"; assessment_id = "quiz-2"; score_percent = 82; completed_at = "2026-11-05T10:00:00Z" }
    )
    completion_ratio = 0.6
    missed_assessments = 1
} | ConvertTo-Json -Depth 5
$accepted = Invoke-RestMethod -Method Post -Uri http://127.0.0.1:8086/api/v1/analysis/tasks/comprehensive -Headers $headers -ContentType "application/json" -Body $body
Invoke-RestMethod -Uri ("http://127.0.0.1:8086" + $accepted.status_url) -Headers $headers
```

Le consommateur RabbitMQ réel et les appels vers MS1/Eureka nécessitent les services correspondants. Les tests unitaires avec doubles vérifient le contrat de publication/consommation et les comportements d’erreur; ils ne remplacent pas une validation d’intégration contre un broker et les microservices réels.

## Migrations

Les connexions utilisent le driver `postgresql+psycopg`. Alembic lit la même configuration MS6 que SQLAlchemy :

```powershell
python -m alembic upgrade head
```

Les migrations `0001_learning_profiles`, `0002_profile_preferences`, `0003_learning_paths`, `0004_analysis_history` et `0005_async_analysis_tasks` créent les profils, préférences, parcours/étapes, historique et tâches asynchrones. Les nouvelles tables et évolutions doivent être ajoutées par migrations versionnées.

## Tests

```powershell
python -m pytest
```

Les tests unitaires utilisent SQLite en mémoire et ne nécessitent pas de Docker. Exécute `python -m pytest -q` depuis ce dossier. Les tests du traitement asynchrone utilisent un broker simulé; l’exécution réelle RabbitMQ, l’application des migrations sur PostgreSQL, l’inscription Eureka et les échanges avec MS1/MS2 restent à valider avec ces dépendances démarrées. Les résultats soumis aux analyses restent explicitement marqués comme non vérifiés auprès de MS2.

### Validation finale du 31 décembre 2026

Rapport détaillé : `docs/MS6_FINAL_VALIDATION_REPORT.md`.

- Suite pytest : **94 passed, 0 failed, 0 skipped in 2.01s** (baseline initiale : `11 failed, 83 passed` due à des doubles de test non mis à jour ; seuls les tests MS6 ont été corrigés, sans affaiblissement d’assertions).
- Image Docker reconstruite séparément : `unilearn-ms6-ai:final-validation` (le conteneur par défaut `unilearn-ms6-ai-1` utilise toujours l’ancienne image `latest`).
- Validation live via Gateway (port `18080` dans cet environnement, `8080` étant occupé) et JWT Keycloak réels temporaires : health/readiness `200` (`database: ok`, `rabbitmq: ok`), Swagger `GET /api/ai/v1/docs` `200`, OpenAPI `GET /api/ai/v1/openapi.json` `200` (20 chemins, serveur `/api/ai`), profil `PUT/GET` `200`, isolation second étudiant `404`, `DELETE` `204`.
- Blocages live : MS1 et MS2 non démarrés (hors périmètre). Recommandations et soumissions asynchrones renvoient `502` faute de vérification d’inscription MS1 ; MS2 est requis pour `review_items`, `study_guidance`, `course-progress` et `study-plan`. Les scénarios officiels du professeur restent inconnus (Blackboard/email non consultés).

## Démonstration isolée MS6 / RabbitMQ / PostgreSQL

Cette pile utilise un projet Compose séparé, un réseau dédié, un RabbitMQ et un PostgreSQL montés en `tmpfs`, ainsi qu’une image MS6 distincte. Aucun volume ni queue du runtime principal n’est réutilisé. L’API est publiée seulement sur `127.0.0.1:8090`; AMQP est limité à `127.0.0.1:5675`. Le démarrage applique Alembic uniquement à la base PostgreSQL neuve et volatile de cette démo.

Dans une nouvelle session PowerShell, avec Docker Desktop disponible :

```powershell
.\scripts\Start-IsolatedValidation.ps1
```

Ce script génère des credentials aléatoires pour les seuls conteneurs de validation sans les afficher ni les écrire dans un fichier. Il vérifie la configuration Compose, construit l’image MS6 isolée, attend la santé des trois services, vérifie PostgreSQL, puis exécute le test RabbitMQ de publication confirmée, NACK, TTL 1000 ms et DLQ confirmée. Il refuse de recréer un projet d’isolation déjà présent.

Dans le workspace de validation courant, cette pile est déjà démarrée. Réexécute directement les scripts de test ci-dessous. `Start-IsolatedValidation.ps1` refusera de recréer les conteneurs existants.

Pour répéter le cycle RabbitMQ sans toucher aux queues métier :

```powershell
.\scripts\Run-IsolatedRabbitRetryDlq.ps1
```

Pour soumettre les trois tâches synthétiques (`performance`, `failure-risk`, `comprehensive`) au serveur isolé, le script demande masqué un bearer token étudiant déjà existant :

```powershell
.\scripts\Invoke-IsolatedAsyncWorkflows.ps1
```

Le script s’arrête sans requête s’il n’y a pas de token valide, vérifie qu’un seul consumer isolé est actif, poste uniquement des données synthétiques, puis interroge le statut persistant. Aucun compte ni credential Keycloak n’est modifié. MS1 doit toujours être démarré séparément pour valider les appels synchrones réels; cette pile n’invente pas ses réponses.
