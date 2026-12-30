# UniLearn — MS2 Quiz

Microservice REST de création et de passage des quiz, propriétaire de sa base de données. Le service est sécurisé par Keycloak (voir [`../KEYCLOAK.md`](../KEYCLOAK.md)) : chaque requête doit porter un jeton du realm `unilearn`. Les tentatives conservent `studentId` et les quiz `courseId`.

## Stack technique

- Java 25, Spring Boot 3.5.16, Spring Cloud 2025.0.3, Maven
- Spring Web, Validation, Data JPA, Actuator, Eureka Client, OpenFeign, Spring AMQP (RabbitMQ)
- PostgreSQL 16 (Docker Compose), H2 (profil `h2`)
- JUnit 5, Mockito, Spring MVC Test

## Modèle de données

| Entité | Champs principaux | Associations |
|---|---|---|
| `Quiz` | id, courseId, title, duration (minutes) | 1-N `Question` (cascade, suppression orpheline), 1-N `Attempt` |
| `Question` | id, text, points | N-1 `Quiz`, 1-N `Option` (cascade, suppression orpheline) |
| `Option` | id, text, correct | N-1 `Question` |
| `Attempt` | id, studentId, score, date | N-1 `Quiz` |

```mermaid
classDiagram
  Quiz "1" --> "0..*" Question : questions
  Question "1" --> "2..*" Option : options
  Quiz "1" --> "0..*" Attempt : attempts
  class Quiz {
    Long id
    Long courseId
    String title
    int duration
  }
  class Question {
    Long id
    String text
    int points
  }
  class Option {
    Long id
    String text
    boolean correct
  }
  class Attempt {
    Long id
    String studentId
    int score
    LocalDateTime date
  }
```

Les contrôleurs renvoient des DTO publics : le champ `correct` n'est jamais sérialisé vers l'API étudiante. Chaque question doit contenir exactement une option correcte.

## API

Toutes les routes sont préfixées par `/api/quizzes`.

| Méthode | Route | Description | Réponses |
|---|---|---|---|
| POST | `/` | Créer un quiz avec questions/options imbriquées | 201, 400 |
| GET | `/` | Lister les quiz, filtre facultatif `?courseId=` | 200 |
| GET | `/{id}` | Lire un quiz (options sans `correct`) | 200, 404 |
| PUT | `/{id}` | Remplacer les données et questions d'un quiz | 200, 400, 404 |
| DELETE | `/{id}` | Supprimer le quiz | 204, 404 |
| POST | `/{id}/questions` | Ajouter une question | 201, 400, 404 |
| POST | `/{id}/submit` | Soumettre les réponses et calculer/enregistrer le score | 200, 400, 404, 409 |
| GET | `/{id}/results` | Lire les tentatives du quiz | 200, 404 |
| GET | `/instance-info` | Nom de l'application, port et identifiant d'instance | 200 |

Les erreurs ont le format `{ "timestamp", "status", "error", "message", "path" }`. `409 Conflict` indique qu'un étudiant a déjà passé le quiz.

## Lancement local

Prérequis : JDK 25, Maven 3.9+ et Docker Desktop. L'infrastructure (PostgreSQL, RabbitMQ, Keycloak) se lance depuis `Backend` :

```powershell
cd ..; docker compose up -d; cd quiz-service
mvn clean test
mvn spring-boot:run
```

Le service écoute sur `http://localhost:8082`. PostgreSQL utilise `quiz_db` et `quiz_user`. Modifiez au besoin les variables `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD`, `QUIZ_DB_URL`, `QUIZ_DB_USERNAME` et `QUIZ_DB_PASSWORD`. Les valeurs par défaut du Compose sont réservées au développement local.

### Sans Docker (H2 et données de démonstration)

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=h2"
```

Le profil `h2` utilise une base mémoire et insère deux quiz (trois questions et quatre options par question). Comme le profil PostgreSQL, il tente l'enregistrement à Eureka ; pour démarrer sans Eureka, ajoutez `--eureka.client.enabled=false` aux arguments.

### Deux instances enregistrées à Eureka

Ajoutez une fois dans `C:\Windows\System32\drivers\etc\hosts` (éditeur lancé en administrateur) :

```text
127.0.0.1 eureka1 eureka2
```

Dans `Backend/eureka-server`, démarrer deux terminaux :

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=peer1"
mvn spring-boot:run "-Dspring-boot.run.profiles=peer2"
```

Puis dans `Backend/quiz-service`, lancer deux terminaux (PostgreSQL doit être prêt) :

```powershell
mvn spring-boot:run
mvn spring-boot:run "-Dspring-boot.run.arguments=--server.port=8092"
```

Les deux instances partagent le même schéma PostgreSQL, et s'enregistrent auprès des deux Eureka : `http://localhost:8761` et `http://localhost:8762`. Vérifier les ports avec `http://localhost:8082/api/quizzes/instance-info` et `http://localhost:8092/api/quizzes/instance-info`.

## Actuator et observabilité

Les endpoints exposés sont ouverts en développement. URLs de test (remplacer le port par `8092` pour la seconde instance) :

| URL | Vérification |
|---|---|
| `http://localhost:8082/actuator/health` | Santé, base de données et probes |
| `http://localhost:8082/actuator/info` | Informations du service |
| `http://localhost:8082/actuator/metrics` | Liste des métriques |
| `http://localhost:8082/actuator/metrics/http.server.requests` | Requêtes HTTP |
| `http://localhost:8082/actuator/prometheus` | Format Prometheus |
| `http://localhost:8082/actuator/mappings` | Routes exposées |
| `http://localhost:8082/actuator/env` | Environnement Spring |
| `http://localhost:8082/actuator/beans` | Beans |
| `http://localhost:8082/actuator/loggers` | Niveaux de logs |

## Tests et exemples HTTP

Exécuter `mvn clean test`. Les exemples complets REST Client sont dans [`requests.http`](requests.http); une collection importable est dans [`postman/UniLearn-Quiz.postman_collection.json`](postman/UniLearn-Quiz.postman_collection.json).

## Captures d'écran

Les captures de la démonstration sont disponibles dans [`docs/img/`](docs/img/) :

### Eureka et instances

Dashboard Eureka : deux pairs répliqués et les deux instances `QUIZ-SERVICE` enregistrées.

![Dashboard Eureka avec les deux instances Quiz](docs/img/eureka-dashboard.png)

Réponse de l'instance Quiz sur le port 8092 :

![Informations de l'instance Quiz 8092](docs/img/instance-8092.png)

### API Quiz

Liste des quiz de démonstration :

![Liste des quiz](docs/img/quiz-api.png)

Détail du premier quiz :

![Détail du quiz 1](docs/img/quiz-api-get1.png)

Réponse uniforme pour un quiz introuvable (404) :

![Erreur API 404](docs/img/quiz-api-404.png)

### Actuator

État de santé, base H2, découverte Eureka et probes :

![Santé Actuator](docs/img/actuator-health.png)

Informations de l'application :

![Informations Actuator](docs/img/actuator-info.png)

Métriques exposées :

![Métriques Actuator](docs/img/actuator-metrics.png)

## Communication synchrone et asynchrone (homework)

MS2 s'enregistre dans Eureka sous le nom **`ms2-quiz`** (`MS2-QUIZ`), la convention de l'équipe (`ms1-courses`, `ms3-reclamations`, `ms4-forum`) et le nom que MS5 (duels-service) appelle déjà.

```mermaid
flowchart LR
  MS2[MS2 Quiz]
  MS2 -- Feign : cours, inscriptions --> MS1[MS1 Cours]
  MS2 -- Feign : créer une réclamation, lister --> MS3[MS3 Réclamations]
  MS2 -- Feign : questions du forum --> MS4[MS4 Forum]
  MS5[MS5 Duels Node.js] -- HTTP via Eureka : corrigé du quiz --> MS2
  MS2 -- quiz.completed --> X{{RabbitMQ<br/>unilearn.events}}
  X -- quiz.completed --> MS5
  MS1 -. course.archived .-> X
  MS3 -. claim.resolved .-> X
  X -- course.archived / claim.resolved --> MS2
```

### Les 7 fonctionnalités de MS2

| # | Type | Fonctionnalité | Endpoint / événement | Services | Logique métier |
|---|---|---|---|---|---|
| 1 | Synchrone, 1 MS | Créer un quiz | `POST /api/quizzes` | MS1 | le cours doit exister (404) et être `PUBLISHED` (409) : pas de quiz sur un brouillon ni sur un cours archivé |
| 2 | Synchrone, 1 MS | Quiz de mes cours | `GET /api/quizzes/my-courses` | MS1 (`/api/enrollments/me`) | seulement les quiz **ouverts** des cours où l'étudiant est inscrit, avec `alreadyTaken` |
| 3 | Synchrone, 2 MS | Contester une note | `POST /api/attempts/{id}/disputes` | MS1 + MS3 | seul l'auteur (403), une fois par tentative (409), dans les 7 jours (409), cours non archivé (409) ; crée une réclamation dans MS3 |
| 4 | Synchrone, 3 MS | Rapport d'un quiz (enseignant) | `GET /api/quizzes/{id}/report` | MS1 + MS3 + MS4 | taux de réussite, réclamations en attente sur le cours, questions non résolues du forum, alertes ; mode dégradé si MS3/MS4 tombent |
| 5 | Asynchrone, publication | Quiz terminé | `quiz.completed` → MS5 | RabbitMQ | publié **après le commit** de la tentative ; `eventId` pour l'idempotence ; MS5 attribue points et badges |
| 6 | Asynchrone, consommation | Cours archivé | `course.archived` ← MS1 | RabbitMQ | ferme tous les quiz du cours ; une tentative sur un quiz fermé → 409 ; idempotent |
| 7 | Asynchrone, consommation | Décision sur une réclamation | `claim.resolved` ← MS3 | RabbitMQ | contestation acceptée → tentative annulée, l'étudiant peut repasser le quiz ; refusée → note confirmée ; ignorée si déjà traitée |

Les fonctions 3 et 7 forment une boucle : la contestation part **en synchrone** vers MS3, la décision revient **en asynchrone**.

### Contrat RabbitMQ de l'équipe

Exchange **`unilearn.events`** (topic, durable). Le corps est en JSON.

| Clé de routage | Producteur | Consommateur (file) | Corps |
|---|---|---|---|
| `quiz.completed` | MS2 | MS5 | `{eventId, attemptId, quizId, courseId, studentId, score, maxScore, passed, occurredAt}` |
| `course.archived` | MS1 | MS2 (`ms2-quiz.course-archived`) | `{courseId, occurredAt}` |
| `claim.resolved` | MS3 | MS2 (`ms2-quiz.claim-resolved`) | `{claimId, status: RESOLVED \| REJECTED, response, occurredAt}` |

Un message illisible est rejeté sans être remis en file (`default-requeue-rejected: false`), pour éviter une boucle de relivraison.

### Intégration avec MS5 (Duels & Badges)

MS5 appelle aussi `GET /api/quizzes/results?studentId=` (résultats de l'étudiant avec `maxScore` et `passed`) pour construire le profil joueur. Voir [`../duels-service/README.md`](../duels-service/README.md) pour la partie de groupe (2 fonctions synchrones et 2 asynchrones en Node.js).

MS5 appelle `GET /api/quizzes/{id}/questions` sur `MS2-QUIZ` pour lancer un duel. Cet endpoint renvoie les questions **avec** `correct` : MS5 garde le corrigé côté serveur, sans le montrer aux joueurs. La gateway le **bloque (403)** pour l'extérieur (route `quiz-answer-key-blocked`) ; seul un service qui passe par Eureka peut l'appeler.

### Erreurs des appels distants

| Situation | Réponse de MS2 |
|---|---|
| Ressource absente chez l'autre service | 404 |
| MS1 sans jeton Keycloak / rôle insuffisant | 401 / 403 |
| Service arrêté ou absent d'Eureka | 503 (sauf rapport : MS3/MS4 en mode dégradé) |
| JSON illisible | 502 |

MS1 exige un jeton Keycloak : `FeignConfig` ajoute le jeton de l'utilisateur courant (SecurityContext) sur chaque appel Feign. Le jeton voyage aussi dans les messages RabbitMQ (`RabbitJwtPropagation`).

### Lancer et tester

1. Démarrer PostgreSQL, RabbitMQ et Keycloak : `docker compose up -d` dans `Backend` (RabbitMQ : http://localhost:15672, `guest` / `guest` ; Keycloak : http://localhost:8180, `admin` / `admin`).
2. Démarrer Eureka (`peer1`, `peer2`), puis MS2.

**Sans les services des coéquipiers — profil `demo`** (Keycloak reste obligatoire : lancer d'abord les 4 requêtes « jeton » de `requests.http`) :

```powershell
mvn spring-boot:run "-Dspring-boot.run.profiles=h2,demo"
```

Le profil `demo` redirige les clients Feign vers des imitations de MS1, MS3 et MS4 servies par MS2 lui-même (`/demo-stubs/...`, mêmes contrats d'API). Ce sont de vrais appels HTTP Feign, visibles dans les logs. Il fournit aussi des endpoints qui **publient de vrais messages RabbitMQ** à la place de MS1 et MS3. Données : cours 1 et 2 `PUBLISHED`, 3 `DRAFT`, 4 `ARCHIVED` ; l'étudiant connecté est `etu-001` ; quiz 1 avec 4 tentatives (25 % de réussite) ; tentative de `etu-001` sur le quiz 2 (1/3, il y a 2 jours).

**Avec les vrais services** : lancer MS2 sans `demo` (profil par défaut ou `h2`), avec MS1, MS3 et MS4 enregistrés dans Eureka.

Toutes les requêtes sont dans [`requests.http`](requests.http), section « Homework ».

| Test | Requête | Attendu |
|---|---|---|
| F1 | `POST /api/quizzes` avec `courseId` 1 / 3 / 4 / 99 | 201 / 409 / 409 / 404 |
| F2 | `GET /api/quizzes/my-courses` | cours 1 et 2 ; quiz 2 `alreadyTaken: true` |
| F3 | `POST /api/attempts/{id}/disputes` (tentative de etu-001) | 201 avec `claimId` ; 2e fois → 409 ; autre étudiant → 403 |
| F4 | `GET /api/quizzes/1/report` | 4 tentatives, 25 %, 1 OPEN + 1 IN_PROGRESS, 1 question non résolue, 3 alertes |
| F5 | `POST /api/quizzes/1/submit` | 200 ; message visible dans la file `demo.quiz-completed` |
| F6 | `POST /demo-stubs/events/course-archived/1` puis soumettre le quiz 1 (autre étudiant) | quiz fermé → 409 |
| F7 | `POST /demo-stubs/events/claim-resolved/{claimId}?status=RESOLVED` | contestation `ACCEPTED`, la tentative disparaît, etu-001 peut repasser le quiz |

Tests unitaires : `mvn clean test` (QuizServiceTest, DisputeServiceTest, QuizReportServiceTest).

### Ce que les coéquipiers doivent publier

- **MS1 (Ayoub)** : publier `course.archived` `{courseId, occurredAt}` sur `unilearn.events` quand un cours passe à `ARCHIVED`.
- **MS3 (Mohamed)** : publier `claim.resolved` `{claimId, status, response, occurredAt}` quand une réclamation passe à `RESOLVED` ou `REJECTED`.
- **MS5 (équipe)** : consommer `quiz.completed` (une file à lui, liée à `unilearn.events`) et ignorer un `eventId` déjà traité.
