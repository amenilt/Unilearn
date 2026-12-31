# Guide d'intégration UniLearn (travail d'équipe)

> Plateforme commune préparée sur la branche **`integration`** : Eureka, API Gateway, Keycloak, RabbitMQ,
> docker-compose, monitoring et front Angular. Chacun **garde son code** ; il suffit de respecter la fiche
> de son service ci-dessous, puis d'ouvrir une **pull request vers `integration`**.

## 1. Lancer la plateforme

```powershell
cd Backend
docker compose up -d --build      # toute l'application : 21 conteneurs (MS1 a MS6, bases, Eureka, Gateway, Keycloak, RabbitMQ, front, monitoring)
docker compose down               # arreter (les donnees restent dans les volumes)
```
(Avant `--build`, construire les jars : `mvn clean package -DskipTests` dans chaque service Java ;
MS2 Quiz est en Java 25.) Test de bout en bout : `powershell -File Documentation/Integration/test-equipe.ps1`.

| Outil | Adresse | Identifiants |
| --- | --- | --- |
| Front | http://localhost:4300 | `etu-001`, `etu-002`, `etu-003` / `password` (STUDENT), `ens-010` / `password` (TEACHER), `admin` / `admin` |
| Eureka | http://localhost:8761 | — |
| Gateway + Swagger | http://localhost:8090/swagger-ui.html (MS2, MS3, MS4, MS5, MS6) | bouton **Authorize** (jeton) |
| Keycloak | http://localhost:8180 | `admin` / `admin` (realm `unilearn`) |
| RabbitMQ | http://localhost:15672 | `guest` / `guest` |
| Grafana / Prometheus | http://localhost:3000 / :9090 | `admin` / `admin` |

MS2 (Ameni) et MS4 (Akrem) sont fusionnés (PR #3, #4, #5) : il n'y a plus de profil `equipe`,
un seul `docker compose up` lance toute l'application. MS1 tourne encore en version de test
(`ms1-cours-test`) en attendant le vrai MS1 d'Ayoub.

## 2. La règle d'or : tout passe par la Gateway

Le front et Postman n'appellent **que** `http://localhost:8090` (ou `/api/...` depuis le front).
La Gateway demande à Eureka où est le service (`lb://nom-eureka`). Si le service n'est pas inscrit,
la route répond **503** : c'est normal tant qu'il n'est pas branché.

## 3. Fiche de chaque microservice

| | MS1 Cours (Ayoub) | MS2 Quiz (Ameni) | MS3 Réclamations (Mohamed) | MS4 Forum (Akrem) | MS5 Duels (partagé) | MS6 AI (Med Aziz) |
| --- | --- | --- | --- | --- | --- | --- |
| Dossier dans `Backend/` | `ms1-cours-test` (à remplacer par le vrai MS1) | `quiz-service` | `reclamation-service` | `services/ms4-forum` | `duels-service` | `../ai/ms6-unilearn-ai` (Python FastAPI) |
| `spring.application.name` | **`ms1-cours`** | **`ms2-quiz`** | `ms3-reclamations` | **`ms4-forum`** | `ms5-duels` | **`MS6-AI`** (py-eureka-client) |
| Port | 8081 | 8086 (dans Docker) | 8083 | 8084 | 8085 | 8086 (8087 sur la machine) |
| Base (conteneur) | `postgres-cours` | `postgres-quiz` | `mysql-reclamations` | `mongo-forum` | `mongo-duels` | `postgres-ms6` |
| URL via la Gateway | `/api/courses/**` | `/api/quizzes/**`, `/api/attempts/**`, `/api/disputes/**` | `/api/claims/**` | `/api/forum/questions/**`, `/api/forum/answers/**` | `/api/duels/**`, `/api/badges/**`, `/api/leaderboard/**`, `/api/notifications/**`, `/api/players/**` | `/api/ai/v1/**` (vers `/api/v1/**`), `/api/ai/health` |

⚠️ **Ne changez pas votre nom Eureka** : la Gateway et MS3 (OpenFeign) l'utilisent déjà.

**MS4 :** le front appelle `/api/forum/questions`, et la Gateway retire `forum` avant d'envoyer à MS4,
qui reçoit `/api/questions`. On ne mélange donc pas les questions du forum avec celles des quiz,
et le code de MS4 ne change pas.

## 4. Ce que chacun doit ajouter dans SON service (checklist)

- [ ] **Dockerfile** à la racine de son dossier : copier [`Dockerfile.template`](Dockerfile.template).
      Puis `mvn clean package -DskipTests` avant `docker compose build`.
- [ ] **Variables d'environnement** : ne rien écrire « en dur ». Le compose fournit déjà l'URL de la base,
      l'URL d'Eureka (`http://eureka:8761/eureka/`) et le port. Vérifier qu'il n'y a pas de `localhost`
      dans votre `application.yml` sans `${VARIABLE:valeur-par-défaut}`.
- [ ] **Actuator** : `/actuator/health` doit répondre (sert au healthcheck et à l'ordre de démarrage).
- [ ] **Sécurité Keycloak** (recommandé, critère 7) : voir la section 5.
- [ ] **Prometheus** (optionnel) : dépendance `micrometer-registry-prometheus`, puis ajouter votre service
      dans `Backend/monitoring/prometheus.yml`.
- [ ] **Front** : remplir **votre onglet** dans `Frontend/unilearn-front/src/app/app.component.ts`
      (onglets « Cours (MS1) », « Quiz (MS2) », « Forum (MS4) » déjà créés), et ajouter vos méthodes
      dans `api.service.ts`. Toujours des URL relatives `/api/...` : jamais `http://localhost:808x`.

**MS1 (Ayoub)** : MS3 lit `GET /api/courses/{id}` et utilise les champs `id`, `title`, `teacherId`
et `available`. Si votre vrai MS1 renvoie d'autres champs (par exemple `status`), prévenez Mohamed :
il adaptera `CourseClient` de son côté.

## 5. Sécuriser son service avec Keycloak (copier-coller)

Realm **`unilearn`**, rôles **STUDENT, TEACHER, ADMIN**, clients `unilearn-front` (public) et
`gateway` (confidentiel). Rien à créer dans Keycloak.

1. Dépendance Maven : `spring-boot-starter-oauth2-resource-server`.
2. Variable à ajouter dans l'`environment` de votre service dans le compose :
   `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWK_SET_URI: http://keycloak:8080/realms/unilearn/protocol/openid-connect/certs`
3. Copier `reclamation-service/src/main/java/tn/esprit/unilearn/reclamation/security/SecurityConfig.java`
   en adaptant le package et les règles (par exemple `hasRole("TEACHER")` pour créer un quiz).
   Les rôles sont lus dans `realm_access.roles`.
4. Si vous appelez un autre service avec Feign, copiez aussi `FeignAuthConfig.java` : il **transmet le
   jeton** automatiquement.

Démo exigée : sans jeton → **401** (Gateway) ; jeton STUDENT sur une action TEACHER → **403** (service).

## 6. Communiquer avec les autres services

**Synchrone (OpenFeign, par nom Eureka)** : `@FeignClient(name = "ms1-cours")`, `"ms2-quiz"`,
`"ms4-forum"`, `"ms3-reclamations"`. Gérez l'indisponibilité : `try/catch FeignException`, puis renvoyez
une erreur claire (503) ou une valeur par défaut. Exemples dans `reclamation-service/.../client/`.

Appels déjà en place vers vos services :

| Appelant | Appelle | Pour quoi |
| --- | --- | --- |
| MS3 | MS1 `GET /api/courses/{id}` | vérifier qu'un cours existe et est ouvert |
| MS3 | MS2 `GET /api/quizzes/{id}`, `/api/quizzes/results?studentId=` | contester une note de quiz, dossier de l'étudiant |
| MS3 | MS4 `GET /api/questions/{id}`, `/api/questions` | signaler un post du forum, suggestion |
| MS5 | MS3 `/api/claims/fair-play/{userId}` | score fair-play d'un joueur |
| MS5 | MS2 `/api/quizzes/{id}`, `/api/quizzes/results?studentId=` (avec le jeton) | questions du duel, vainqueur d'après les notes officielles |
| MS2 | MS1 `/api/courses/{id}`, `/api/enrollments/me` | cours PUBLISHED ? quiz de mes cours |
| MS2 | MS3 `POST /api/claims` | contestation de note → réclamation (règle MS3 : une réclamation COURSE par étudiant et par cours) |
| MS2 | MS4 `/api/questions?course=` | rapport du quiz |
| MS6 | MS1 `/api/courses?status=PUBLISHED`, `/api/enrollments/me` (avec le jeton) | recommandations ; vérification des inscriptions avant une analyse asynchrone |
| MS6 | MS2 `/api/quizzes/insights/me` | statistiques de quiz pour les recommandations : **pas encore fourni par MS2** (voir ci-dessous) |

**Asynchrone (RabbitMQ)** : exchange `unilearn.events` (type *topic*), hôte `rabbitmq:5672`.

| Routing key | Publié par | Écouté par | Contenu |
| --- | --- | --- | --- |
| `claim.status.changed` | MS3 | MS5 | réclamation qui change de statut |
| `claim.escalated` | MS3 | MS5 | réclamation urgente non traitée |
| `duel.disputed` | MS5 | MS3 | duel contesté → réclamation créée |
| `forum.answer.accepted` | MS4 | MS5 | réponse acceptée → +5 points et badge « Bon samaritain » pour son auteur |

**Contrat de `forum.answer.accepted`** (JSON) : `{ "questionId", "answerId", "authorId", "acceptedBy", "courseId", "at" }`.
`authorId` est l'auteur de la **réponse** (c'est lui qui gagne le badge). Le compose fournit déjà
`SPRING_RABBITMQ_HOST=rabbitmq` à MS4. Côté MS4 : `spring-boot-starter-amqp`, un `TopicExchange("unilearn.events")`,
un `Jackson2JsonMessageConverter`, puis `rabbitTemplate.convertAndSend("unilearn.events", "forum.answer.accepted", event)`
dans la méthode qui accepte une réponse.

Pour publier un nouvel événement (par exemple `quiz.submitted`), utilisez le même exchange, avec une
routing key `<service>.<evenement>`, et prévenez l'équipe.

**RabbitMQ de MS6** : exchanges propres `unilearn.ms6.tasks` (+ `.retry` et `.dlx`), file
`unilearn.ms6.analysis.tasks`, clé `analysis.task` : analyses asynchrones avec nouvel essai et file
des messages en échec (DLQ). Même serveur RabbitMQ que le reste de l'équipe, sans conflit.

### Contrat à ajouter : MS2 → MS6 (statistiques de quiz)
Les recommandations de MS6 appellent `GET /api/quizzes/insights/me?courseId=` sur MS2, avec le jeton de l'étudiant.
Réponse attendue : une liste, un objet par cours, pour l'utilisateur du jeton (`preferred_username`) :
`{ "courseId", "attemptCount", "averageScorePercent", "latestScorePercent", "bestScorePercent", "weakTopics": [], "lastAttemptAt" }`.
Tant que MS2 ne le fournit pas, les recommandations de MS6 répondent 502 ; le reste de MS6 fonctionne.
L'assistant pédagogique de MS6 lit aussi le contenu des cours dans le vrai MS1 (étape d'Ayoub).

## 7. Microservice partagé : MS5 Duels (Node.js)

- **Besoin réel** : des duels de quiz **en temps réel** entre étudiants, avec classement et badges.
  Node.js est bien adapté aux événements et aux WebSocket, et MongoDB aux profils et badges flexibles.
- Inscrit dans Eureka (`ms5-duels`), routé et protégé par la Gateway, il consomme et publie sur RabbitMQ,
  et il est utilisé par MS3 et par le front (onglet « Duels et badges »).

## 8. Scénario de démo de bout en bout

1. L'étudiant se connecte sur le front (**Keycloak**).
2. Il voit les cours (**MS1**) et passe un quiz (**MS2**).
3. Il conteste sa note : la réclamation est créée dans **MS3**, qui vérifie le quiz dans MS2 par **Feign**.
4. L'enseignant (`ens-010`) traite la réclamation dans **MS3**, qui publie un message **RabbitMQ**.
5. **MS5** reçoit le message : notification et badge « Voix entendue » dans l'onglet Duels.
6. Bonus : on arrête un service, et la Gateway répond **503** proprement (résilience).

## 9. Comment contribuer (Git)

```bash
git fetch origin
git checkout -b feature/<votre-ms>-integration origin/integration
# copier votre service dans Backend/<dossier> (voir tableau), ajouter le Dockerfile
git add Backend/<dossier> && git commit -m "feat(<ms>): integration plateforme commune"
git push -u origin feature/<votre-ms>-integration
# puis ouvrir une Pull Request vers "integration"
```

Ne modifiez pas les fichiers de la plateforme (Gateway, compose, realm) sans en parler : proposez
le changement dans votre PR, et l'intégrateur (Mohamed) le valide.
