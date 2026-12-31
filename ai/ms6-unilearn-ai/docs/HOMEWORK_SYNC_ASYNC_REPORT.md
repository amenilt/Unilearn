# Rapport technique — Homework Communication Synchrone et Asynchrone

> **Document historique (passes antérieures).** Voir `MS6_FINAL_VALIDATION_REPORT.md` pour la validation finale du 2026-12-31 : suite `94 passed, 0 failed, 0 skipped in 2.01s`, image Docker reconstruite et testée, readiness DB/RabbitMQ `ok`, auth Keycloak/profil/Swagger via Gateway validés live, MS1/MS2 live toujours bloqués (et hors périmètre). Depuis ce rapport, MS6 appelle aussi MS2 (`/api/quizzes/insights/me`) et expose cinq types de tâches asynchrones (`performance`, `failure_risk`, `comprehensive`, `course_progress`, `study_plan`).

**Périmètre exécuté :** MS6 AI uniquement. Aucun microservice n’a été créé et MS1 n’a pas été modifié.  
**Branche observée :** `sync/unify-main`.  
**Source Blackboard :** la page du devoir disponible dans le cours Web Distribuées. Elle demande notamment des fonctionnalités synchrones vers un microservice, des interactions synchrones avec au moins deux microservices, trois fonctionnalités asynchrones métier et, au niveau groupe, l’intégration du microservice partagé avec les services Spring. Aucun document joint au devoir n’était visible lors de la consultation précédente. Cette implémentation ne prétend donc pas couvrir des consignes présentes dans des pièces jointes non accessibles.

## Résumé

MS6 dispose maintenant de clients REST synchrones configurables vers MS1, d’une résolution Eureka facultative et de tâches d’analyse asynchrones persistées, publiées vers RabbitMQ et consommées dans MS6. Les trois tâches réutilisent des traitements déjà présents dans le domaine AI : synthèse de performance, estimation heuristique du risque et analyse combinée.

**État : partiellement réalisé, pas encore validé contre l’infrastructure réelle.** La suite MS6 passe, les migrations ont été exécutées sur SQLite en mémoire et l’application démarre en configuration isolée. Docker n’était pas disponible; la connexion au vrai RabbitMQ, l’application des migrations sur PostgreSQL, et les appels vers MS1/Eureka ne sont donc pas vérifiés. En outre, la demande Blackboard exigeant un échange avec au moins deux microservices, dont les services Spring du groupe, ne peut pas être satisfaite ni démontrée dans le périmètre MS6-only.

## Exigences Blackboard et correspondance MS6

| Exigence disponible | État | Éléments MS6 | Limite / preuve manquante |
|---|---|---|---|
| Communication synchrone REST entre services | PARTIALLY COMPLETED | Recommandations et assistant appellent les contrats REST MS1; bearer transmis, timeout HTTP de 5 s, erreurs d’amont explicites. | Tests avec doubles et tests de découverte réussis; MS1 réel non démarré/non vérifié. |
| Deux opérations synchrones vers un microservice | PARTIALLY COMPLETED | Catalogue des cours publiés et inscriptions; l’assistant récupère les chapitres/leçons. | Toutes ces opérations dépendent de MS1; elles ne prouvent pas l’intégration avec deux microservices différents. |
| Interactions synchrones avec au moins deux microservices | BLOCKED | Aucun second microservice autorisé/créé dans cette tâche. | Nécessite le second service de l’équipe, son contrat et son accès; pas de simulation présentée comme une intégration. |
| Trois fonctionnalités asynchrones métier | PARTIALLY COMPLETED | Tâches `performance`, `failure_risk`, `comprehensive`; API, persistance, producteur, consommateur, retry et DLQ implémentés. | Tests de logique et de transport simulé réussis; publication/consommation sur RabbitMQ réel non vérifiée faute de Docker. |
| Exchanges, files, routage, ack et erreurs | PARTIALLY COMPLETED | Exchanges directs durables, file de tâches, file de retry à TTL, DLQ; ack après traitement, nack des échecs transitoires, confirmation de publication. | Topologie déclarée par le code; vérification sur broker réel à exécuter. |
| Intégration du service partagé avec des services Spring | BLOCKED | MS6 est le seul service autorisé ici. | Il faut intégrer MS6 avec les services Spring réellement accessibles; l’exigence ne peut être marquée complète à partir de MS6 seul. |
| Sécurité des routes de tâches | COMPLETED (tests applicatifs) | Routes protégées par le contrôle étudiant existant; statut limité au propriétaire de la tâche. | La validation de bout en bout avec Keycloak réel reste à faire. |

### Flux synchrones implémentés

1. **Recommandations** : MS6 demande les cours `PUBLISHED` et les inscriptions de l’étudiant à MS1. Il transmet le bearer courant et exclut les cours déjà suivis.
2. **Assistant pédagogique** : MS6 demande à MS1 les chapitres et leçons du cours, puis construit une réponse avec les sources accessibles.
3. **Découverte** : lorsque `MS6_EUREKA_SERVER_URL` est défini, MS6 recherche les instances `UP` du service `MS1-COURSES`, avec rotation entre instances. Le timeout de découverte est configurable (`MS6_MS1_DISCOVERY_TIMEOUT_SECONDS`, défaut 1 s); le timeout HTTP MS1 reste 5 s. Sans Eureka, l’URL `MS6_MS1_COURSES_URL` existante est utilisée.

Ces flux sont synchrones : le résultat HTTP amont est requis pour terminer la requête MS6. Ils ne constituent pas une intégration à un second microservice.

### Flux asynchrones implémentés

| Route | Traitement réutilisé | Réponse / consultation |
|---|---|---|
| `POST /api/v1/analysis/tasks/performance` | Synthèse des résultats soumis (moyenne, médiane, évolution). | `202 Accepted`, `Location`, puis `GET /api/v1/analysis/tasks/{task_id}`. |
| `POST /api/v1/analysis/tasks/failure-risk` | Indicateur heuristique explicable à partir des notes, progression et évaluations manquées. | Même contrat de tâche. |
| `POST /api/v1/analysis/tasks/comprehensive` | Synthèse et risque dans une tâche combinée. | Même contrat de tâche. |

Le corps est validé, associé au sujet authentifié et persisté dans `async_analysis_tasks` avant publication. Le message JSON versionné contient `taskId`, `subjectId`, `taskType` et `schemaVersion`; la charge des résultats reste en base. Le consommateur vérifie le sujet/type, persiste les résultats et n’effectue pas une seconde fois une tâche déjà terminale. Les résultats d’analyse demeurent des données soumises par l’étudiant, non vérifiées auprès d’un service de notes.

Topologie déclarée :

- Exchange principal direct : `unilearn.ms6.tasks`, routing key `analysis.task`.
- Queue durable : `unilearn.ms6.analysis.tasks`.
- Exchange/queue de retry : `unilearn.ms6.tasks.retry` / `unilearn.ms6.analysis.tasks.retry`, avec TTL configurable.
- Exchange/file d’échec : `unilearn.ms6.tasks.dlx` / `unilearn.ms6.analysis.tasks.dlq`.
- Publication persistante avec confirmation requise; ack après succès; nack sans requeue explicite en cas d’erreur transitoire afin que le dead-lettering vers la file de retry s’applique.

## Configuration et exécution

RabbitMQ est ajouté au `docker-compose.yml` sous `rabbitmq-ms6`, avec healthcheck, volume nommé et ports hôte liés à `127.0.0.1`. MS6 attend la santé du broker en Compose. Les variables de développement sont documentées dans `.env.example`; ce fichier ne contient que des valeurs placeholders. Ne pas committer un vrai `.env` ni remplacer les mots de passe locaux existants.

Après avoir préparé un `.env` local avec des mots de passe de développement, la commande attendue depuis la racine du dépôt est :

```powershell
docker compose up --build -d keycloak postgres-ms6 rabbitmq-ms6 ms6-ai
docker compose ps keycloak postgres-ms6 rabbitmq-ms6 ms6-ai
```

Cette commande n’a pas été exécutée dans cette validation : `docker info` a indiqué que le daemon Docker ne répondait pas. Aucun conteneur ni volume n’a été démarré, arrêté, supprimé ou migré.

Avec l’API, PostgreSQL, RabbitMQ et Keycloak fonctionnels, utiliser un token d’étudiant local sans l’inscrire dans le dépôt :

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
$accepted
Invoke-RestMethod -Uri ("http://127.0.0.1:8086" + $accepted.status_url) -Headers $headers
```

La première réponse devrait être `202` avec l’identifiant et l’URL de statut; la réponse de statut peut d’abord être `queued` ou `processing`, puis doit devenir `succeeded` avec `result_data`. Cette séquence réelle reste à exécuter quand le broker et PostgreSQL seront disponibles.

## Validation réellement effectuée

| Vérification | Résultat observé |
|---|---|
| Tests ciblés communication, santé et résolution Eureka | `36 passed`, exit code 0. |
| Suite MS6 complète | `75 passed`, exit code 0 (`python -m pytest -q` depuis `ai/ms6-unilearn-ai`). |
| Migrations Alembic | `alembic upgrade head` réussi avec `MS6_DEMO_DATABASE_URL=sqlite+pysqlite:///:memory:`; aucune base persistante utilisée. |
| Compilation Python | `python -m compileall -q app tests` réussi. |
| Configuration Docker Compose | `docker compose config --quiet` réussi avec des variables factices; aucun conteneur n’a été démarré. |
| Démarrage API isolé, mode démo/SQLite en mémoire | Démarrage, `GET /health`, `GET /health/ready` et `GET /openapi.json` répondent `200`. |
| Démarrage API hors mode démo | `GET /health` et `/openapi.json` répondent `200`; une route tâche sans bearer répond `401`. |
| Publication/consommation | Contrats testés avec doubles : sérialisation JSON, confirmation, traitement, persistance, idempotence, ack et retry/nack. Pas de preuve de connexion RabbitMQ réelle. |
| PostgreSQL / RabbitMQ / Eureka / MS1 réels | NON VÉRIFIÉS : daemon Docker indisponible; services externes non démarrés. |

Les appels synchrones ont également des tests unitaires de résolution Eureka (filtre `UP`, rotation, indisponibilité) et des tests de contrat MS1 simulant les chemins HTTP et le bearer. Ils ne démontrent pas un échange réseau avec MS1.

## Fichiers changés pour ce travail

- Configuration/dépendances : `.env.example`, `docker-compose.yml`, `ai/ms6-unilearn-ai/pyproject.toml`, `ai/ms6-unilearn-ai/app/core/config.py`, `ai/ms6-unilearn-ai/app/db/session.py`.
- REST et découverte : `ai/ms6-unilearn-ai/app/api/async_analysis.py`, `ai/ms6-unilearn-ai/app/api/dependencies.py`, `ai/ms6-unilearn-ai/app/api/health.py`, `ai/ms6-unilearn-ai/app/api/openapi_responses.py`, `ai/ms6-unilearn-ai/app/services/service_discovery.py`, `ai/ms6-unilearn-ai/app/services/course_catalog.py`, `ai/ms6-unilearn-ai/app/services/course_content.py`, `ai/ms6-unilearn-ai/app/services/recommendations.py`, `ai/ms6-unilearn-ai/app/api/assistant.py`.
- Tâches/messages : `ai/ms6-unilearn-ai/app/models/async_analysis_task.py`, `ai/ms6-unilearn-ai/app/models/__init__.py`, `ai/ms6-unilearn-ai/app/schemas/async_analysis.py`, `ai/ms6-unilearn-ai/app/repositories/async_analysis_tasks.py`, `ai/ms6-unilearn-ai/app/services/async_analysis_tasks.py`, `ai/ms6-unilearn-ai/app/services/async_analysis_processor.py`, `ai/ms6-unilearn-ai/app/services/async_task_broker.py`, `ai/ms6-unilearn-ai/app/main.py`.
- Migration/tests/docs : `ai/ms6-unilearn-ai/alembic/env.py`, `ai/ms6-unilearn-ai/alembic/versions/0005_async_analysis_tasks.py`, `ai/ms6-unilearn-ai/tests/test_async_analysis.py`, `ai/ms6-unilearn-ai/tests/test_db_session.py`, `ai/ms6-unilearn-ai/tests/test_service_discovery.py`, `ai/ms6-unilearn-ai/tests/test_ms1_contracts.py`, `ai/ms6-unilearn-ai/README.md`, `ai/ms6-unilearn-ai/docs/HOMEWORK_SYNC_ASYNC_REPORT.md`.

Le worktree contenait déjà d’autres modifications locales MS6 et hors MS6; elles n’ont pas été annulées ni considérées comme une preuve de conformité à ce devoir. Aucun changement de code MS1 n’a été entrepris dans ce travail.

## Travail restant (priorité)

**P0 — preuve d’intégration** : avec Docker disponible, démarrer RabbitMQ et PostgreSQL locaux, appliquer Alembic sur une base de test dédiée, puis prouver au minimum la publication, la consommation et le résultat persisté pour les trois types de tâche; vérifier la route readiness pendant une panne contrôlée du broker. Ne pas utiliser ni supprimer un volume utilisateur.

**P1 — communication inter-microservices** : démarrer MS1/Eureka et vérifier les appels REST, le bearer, le timeout, les erreurs, l’inscription/découverte et les routes Gateway. Identifier avec l’équipe le second microservice et son contrat pour remplir l’exigence Blackboard « au moins deux microservices ».

**P1 — exigence de groupe** : intégrer et valider MS6 avec les services Spring réellement exigés par le cours, uniquement après confirmation qu’ils sont disponibles et dans le périmètre autorisé. MS6 seul ne satisfait pas cette exigence de groupe.

**P2 — preuve pédagogique** : comparer ce rapport à toute pièce jointe ou consigne Blackboard supplémentaire dès qu’elle est accessible; ajuster ensuite la matrice plutôt que supposer son contenu.

## Verdict

**Implémentation MS6 : présente et testée avec SQLite, tests HTTP et doubles de broker.**  
**Communication RabbitMQ et PostgreSQL réelle : non vérifiée.**  
**Conformité complète au devoir de groupe : non atteinte**, car elle requiert au moins un second microservice et des services Spring hors de la portée MS6-only.

## Reprise d'audit — 11 décembre 2026

### État du dépôt et de l'environnement

- Branche active : `sync/unify-main`, en avance sur aucune modification Git distante signalée par `git status`.
- Le worktree contient des modifications staged et unstaged ainsi que de nombreux fichiers MS6 non suivis. Elles préexistaient à cette reprise et ont été conservées. En particulier, une migration staged du squelette `Backend/cours-service` de Gradle vers Maven est déjà présente; ne pas la confondre avec le service actif `backend/services/ms1-courses`.
- `.env` existe; ses valeurs n'ont pas été lues. Aucun secret n'a été affiché.
- Docker Desktop et son processus backend existent, mais `docker ps --all` échoue sur l'accès au named pipe Docker (`Access is denied`). La liste des conteneurs actifs reste donc **impossible à établir**, pas « vide ».
- Aucun listener Windows n'a été retourné sur les ports contrôlés : 3306, 5432, 5433, 5672, 15672, 8080, 8081, 8086, 8180, 8761 et 8888. Cela ne remplace pas l'inventaire Docker, qui est bloqué. Aucun service n'a été arrêté.
- Aucun PDF n'a été trouvé dans `docs/`, `Documentation/` ni `ai/ms6-unilearn-ai/`. Le PDF « Atelier_3_Communication Synchrone (1).pdf » n'a pas été lu : ses consignes précises restent à vérifier.
- Les résultats antérieurs ci-dessus proviennent du présent rapport : il consigne 75 tests MS6 réussis et 36 tests ciblés, mais aucun fichier de sortie JUnit/pytest versionné n'a été trouvé. Ces résultats ne sont pas rerun ni indépendamment confirmés pendant cette reprise.

### Matrice vérifiée à partir des éléments actuellement disponibles

| Exigence disponible | État de l'implémentation | Preuve existante et limite |
|---|---|---|
| Logique isolée des trois analyses | **Conforme et testé (unitaire, SQLite)** | Les trois calculs et l'écriture de résultat sont vérifiés localement. Cela ne valide pas RabbitMQ ni PostgreSQL. |
| MS6 appelle MS1 en REST pour catalogue, inscriptions et leçons | **Implémenté mais non testé réellement** | Les clients transmettent le bearer, valident le JSON et bornent les requêtes HTTP à 5 s. Les tests remplacent `urlopen`; aucun échange réseau avec MS1 n'est prouvé. |
| Réponses HTTP et indisponibilité MS1 | **Partiellement implémenté** | L'assistant transforme une panne amont simulée en 502. Les vrais statuts HTTP amont et un timeout réseau réel n'ont pas de preuve d'intégration. |
| Eureka, sélection d'instances `UP`, fallback direct | **Implémenté mais non testé réellement** | Les tests utilisent un opener factice et vérifient la rotation/le fallback. L'inscription MS6 utilise un client Eureka simulé; aucun registre réel n'a été interrogé. |
| Propagation et validation JWT | **Implémenté mais non testé réellement** | RS256, émetteur, sujet et rôle sont testés avec une clé locale et un client JWKS simulé; Keycloak réel et propagation via Gateway ne sont pas validés. |
| Routes Gateway vers MS6 | **Implémenté mais non testé réellement** | `infra/config/gateway.yml` définit la santé et la réécriture `/api/ai/v1/**`. Le test Gateway vérifie le locator et son filtre d'identifiants, pas ces routes ni leur appel à MS6. |
| Interaction avec au moins deux microservices (exigence rapportée de Blackboard) | **Manquant** | MS6 appelle MS1 uniquement. Un second service de l'équipe et son contrat sont nécessaires. |
| Trois fonctions asynchrones : `performance`, `failure_risk`, `comprehensive` | **Partiellement implémenté** | Les routes, le traitement, le stockage et le broker sont codés; le processeur est testé sur SQLite et la publication utilise un broker factice. Aucun cycle RabbitMQ/PostgreSQL réel n'est démontré. |
| Exchange, queues, routing keys, publication persistante et confirmation | **Partiellement implémenté** | La topologie est codée et inspectée sur un faux channel/faux ACK. Le routage et la confirmation d'un broker réel ne sont pas prouvés. |
| ACK/NACK, retry à TTL et DLQ | **Partiellement implémenté** | ACK/NACK et arguments de queues sont testés avec doubles. Les publications DLQ, l'épuisement des tentatives et le cycle de retry ne sont pas démontrés contre RabbitMQ réel. |
| Persistance des tâches et résultats dans PostgreSQL | **Implémenté mais non testé réellement** | Les migrations `0001`–`0005` et les tests SQLite ne prouvent pas leur application PostgreSQL ni la survie à un redémarrage avec PostgreSQL. |
| Consignes précises de l'Atelier 3 manquant | **Impossible à vérifier sans le PDF** | Ne pas déduire les critères, livrables ou commandes exactes du seul titre de l'atelier. |

### Lecture de l'architecture et points de vigilance

- Le chemin nominal est cohérent : `MS6-AI` est le nom enregistré, `MS1-COURSES` est l'identifiant recherché par MS6 et les routes Gateway utilisent ces mêmes identifiants. Le fallback Eureka → URL directe est codé. Il faut toutefois que Eureka soit joignable au démarrage de MS6 si l'inscription est configurée; une panne ultérieure du registre et une panne au démarrage sont deux scénarios différents.
- Les appels synchrones aux cours et au contenu utilisent 5 secondes; la découverte Eureka utilise 1 seconde par défaut. Les erreurs du client amont sont présentées à l'appelant MS6 comme 502. Le timeout HTTP n'est pas exposé en configuration.
- L'API crée/commit la ligne de tâche avant de publier dans RabbitMQ. Une erreur de publication connue marque la tâche `failed` et renvoie 503, mais une panne du processus entre le commit et la publication peut laisser une tâche `queued` sans message. Il n'y a pas d'outbox transactionnelle.
- La reprise après livraison dupliquée est prévue pour les tâches déjà terminales, mais les tests et le préfetch couvrent surtout un consommateur local. Aucune validation multi-worker/concurrente n'est présente.
- Le `README.md` racine et `docs/architecture.md` gardent des passages indiquant que MS6/RabbitMQ sont encore planifiés, alors que Compose et le sous-projet MS6 les contiennent déjà. Ces passages sont à réconcilier après validation, sans effacer l'historique utile.

### Plan de validation reproductible

Ce plan est à exécuter quand le named pipe Docker est accessible. Il ne demande pas de supprimer de volume. Vérifier d'abord les ports et `docker compose ps -a`; réserver un nom de projet Compose distinct (`unilearn-validation-20261211`) afin que PostgreSQL, RabbitMQ et Keycloak utilisent des volumes de validation séparés. Ne pas lancer le service `mysql-ms1` du Compose partagé pour cette validation, car son nom de conteneur et son volume sont fixes. Préparer plutôt un MySQL temporaire sans volume sur un port libre (par exemple 13306) pour MS1.

1. **Démarrer l'infrastructure isolée.** Depuis la racine, lancer dans PowerShell `docker compose -p unilearn-validation-20261211 up -d postgres-ms6 rabbitmq-ms6 keycloak`. Attendre les healthchecks. Fournir les mots de passe par le `.env` local sans les afficher ni les committer. Les ports hôtes par défaut à contrôler sont 5433, 5672, 15672 et 8180.
2. **Démarrer le socle Spring.** Suivre les commandes déjà décrites dans le README pour Config Server, Eureka et Gateway. Dans un terminal de validation séparé, lancer un MySQL `mysql:8.0` temporaire sans volume sur `127.0.0.1:13306` :

   ```powershell
   $env:MYSQL_DATABASE = 'unilearn_validation'
   $env:MYSQL_USER = 'unilearn_validation'
   $env:MYSQL_PASSWORD = $env:MS1_VALIDATION_DB_PASSWORD
   $env:MYSQL_ROOT_PASSWORD = $env:MS1_VALIDATION_ROOT_PASSWORD
   docker run -d --name unilearn-validation-ms1-db -p 127.0.0.1:13306:3306 --env MYSQL_DATABASE --env MYSQL_USER --env MYSQL_PASSWORD --env MYSQL_ROOT_PASSWORD mysql:8.0
   ```

   `MS1_VALIDATION_DB_PASSWORD` et `MS1_VALIDATION_ROOT_PASSWORD` doivent être des variables locales de validation, distinctes des secrets existants. Régler MS1 avec `MS1_DB_HOST=127.0.0.1`, `MS1_DB_PORT=13306`, `MS1_DB_NAME=unilearn_validation`, `MS1_DB_USER=unilearn_validation` et `MS1_DB_PASSWORD` égal au mot de passe de test, puis démarrer MS1 avec Flyway, Keycloak réel et Eureka. Vérifier `/actuator/health`, la présence de `MS1-COURSES` dans Eureka, puis `/gateway/default` côté Config Server.
3. **Démarrer MS6 sur cette stack.** Dans le terminal de Compose, définir `MS6_EUREKA_SERVER_URL=http://host.docker.internal:8761/eureka/` et `MS6_EUREKA_INSTANCE_HOST=127.0.0.1`, puis lancer `docker compose -p unilearn-validation-20261211 up --build -d ms6-ai`. Vérifier `docker compose ... ps`, les logs de démarrage et `python -m alembic current` dans `ms6-ai`; l'attendu est la tête `0005_async_analysis_tasks`. Vérifier `/health` et `/health/ready` (HTTP 200, PostgreSQL et RabbitMQ `ok`) puis que `MS6-AI` apparaît `UP` dans Eureka.
4. **Vérifier la communication synchrone réelle.** Créer avec un compte enseignant de test un cours publié, un chapitre et une leçon dans MS1; inscrire un étudiant de test. Avec le bearer réel de cet étudiant, créer son profil MS6, appeler `/api/v1/recommendations/courses` et `/api/v1/assistant/chat`. Vérifier que le cours apparaît/reste exclu selon l'inscription et que l'assistant cite la leçon MS1. Vérifier directement les mêmes données dans MS1 avec les routes attendues `/api/courses?status=PUBLISHED`, `/api/enrollments/me` et `/api/courses/{id}/chapters`.
5. **Tester sécurité, erreurs, délais et découverte.** Vérifier un bearer valide puis invalide (401 sur les routes MS6 protégées), le refus d'un rôle non étudiant (403), et un jeton étudiant transmis à MS1. Un refus MS1 doit être constaté comme erreur amont 502 côté MS6. Pour le timeout, utiliser un serveur HTTP de test qui accepte la connexion puis retarde sa réponse au-delà de 5 s et configurer temporairement l'URL MS1 de l'instance de validation. Pour tester le fallback direct, démarrer MS6 avec Eureka joignable, puis rendre Eureka temporairement indisponible tout en gardant MS1 joignable et vérifier l'appel direct; restaurer Eureka avant le test Gateway.
6. **Vérifier les routes Gateway réellement.** Avec les deux services `UP`, appeler `GET /api/ai/health`, `GET /api/ai/health/ready`, une route `/api/ai/v1/...` protégée avec bearer et une route MS1 `/api/courses`. Vérifier les statuts, le chemin réécrit et la propagation de l'en-tête `Authorization`; comparer aussi la configuration reçue sur `/gateway/default` à `infra/config/gateway.yml`.
7. **Vérifier RabbitMQ et PostgreSQL réels.** Soumettre une tâche de chacun des trois types. Vérifier chaque `202`, `Location`, transition jusqu'à `succeeded`, résultat propre au type, ligne PostgreSQL et messages/compteurs RabbitMQ. Lire une tâche avec un second étudiant et attendre `404`. Redémarrer seulement le conteneur MS6 du projet de validation, puis relire le résultat pour prouver qu'il reste en PostgreSQL.
8. **Vérifier panne et DLQ sans toucher aux services usuels.** Dans ce seul projet de validation, arrêter puis relancer uniquement son RabbitMQ; observer `/health/ready` passer à 503 puis revenir à 200. Publier un message JSON invalide dans l'exchange de test et vérifier sa présence en DLQ. Pour prouver le retry jusqu'à épuisement, il faut injecter une panne transitoire déterministe du processeur dans un harnais d'intégration : le dépôt n'a pas de point d'injection ni de test broker réel pour cette branche. Ne pas conclure que retry/DLQ sont validés en production sur la seule base des tests factices.
9. **Conserver les preuves et nettoyer seulement le projet de test.** Archiver les commandes, versions/images, statuts HTTP, identifiants de tâches, état Alembic, queues et logs sans token ni secret. À la fin, arrêter uniquement le projet nommé `unilearn-validation-20261211`, sans `down -v`; conserver ses volumes jusqu'à décision explicite de nettoyage.

Ce plan valide le trajet MS6 ↔ MS1 et les composants locaux, mais ne satisfait pas l'exigence rapportée de deux microservices distincts. Il faut le contrat d'un second microservice de groupe pour ajouter ce trajet à la validation. Le contenu précis de l'Atelier 3 et tout ajout de consignes Blackboard restent en attente du PDF.
