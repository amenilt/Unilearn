# Sécurité UniLearn avec Keycloak (partie Ameni : Keycloak, Gateway, MS2 Quiz, MS5 Duels)

Le guide du cours utilise le projet « recrutement ». UniLearn garde les conventions déjà choisies par l'équipe (MS1 les utilise) :

| Élément | Valeur |
|---|---|
| Realm | `unilearn` |
| Client | `unilearn-client` (public, *Direct Access Grants* activé) |
| Rôles | `STUDENT`, `TEACHER`, `ADMIN` |
| Utilisateurs de test | `etu-001` / `password` (STUDENT) · `etu-002` / `password` (STUDENT) · `prof-001` / `password` (TEACHER) · `admin` / `admin` (ADMIN + TEACHER + STUDENT) |
| Console Keycloak | http://localhost:8180 (`admin` / `admin`) |
| Émetteur (claim `iss`) | `http://localhost:8180/realms/unilearn` |

Les noms d'utilisateur `etu-001`, `etu-002` sont ceux des données de démonstration de MS2.

## Étape 1 — Conteneur Keycloak et ordre de lancement

Fichier [`docker-compose.yml`](docker-compose.yml), service `keycloak` :

- image `quay.io/keycloak/keycloak:26.0`, commande `start-dev --import-realm` ;
- port `8180` sur le PC (le `8080` est pris par la gateway) ;
- **healthcheck** sur `/health/ready` : Keycloak n'est « healthy » qu'une fois le realm importé.

Ordre de lancement :

```
postgres, rabbitmq, keycloak (healthy)  ->  eureka1, eureka2  ->  ms2-quiz, ms5-duels  ->  api-gateway
```

Chaque service applicatif déclare `depends_on: keycloak: { condition: service_healthy }` et `restart: unless-stopped`.

Deux façons de lancer :

```powershell
cd Backend
docker compose up -d                          # infrastructure seule (services lancés dans IntelliJ / npm)
docker compose --profile apps up -d --build   # tout en conteneurs (faire d'abord Maven "package" de eureka-server, api-gateway, quiz-service)
```

## Étape 2 — Le realm

[`keycloak/unilearn-realm.json`](keycloak/unilearn-realm.json) est importé au premier démarrage : realm, client, rôles et utilisateurs. Il garde aussi le client `unilearn-ms6-demo` de l'équipe.

Pour le faire à la main, dans la console : Create realm `unilearn` → Realm roles `STUDENT`, `TEACHER`, `ADMIN` → Clients → Create client `unilearn-client` (OpenID Connect, Client authentication OFF, Standard flow + Direct access grants, redirect URIs `*`) → Users → Add user → Credentials (Temporary OFF) → Role mapping.

## Étape 3 — Démarrer et vérifier

```powershell
docker compose up -d
docker ps          # unilearn-keycloak doit être "healthy" (environ 1 min)
```

- Console : http://localhost:8180 → realm `unilearn` → Users : les 4 utilisateurs.
- Configuration OIDC : http://localhost:8180/realms/unilearn/.well-known/openid-configuration (`"issuer": "http://localhost:8180/realms/unilearn"`).

## Étape 4 — Brancher les microservices (pom + application.yml)

`pom.xml` de **api-gateway** et **quiz-service** :

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-oauth2-resource-server</artifactId>
</dependency>
```

`application.yml` des deux services :

```yaml
spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: ${KEYCLOAK_ISSUER_URI:http://localhost:8180/realms/unilearn}
          jwk-set-uri: ${KEYCLOAK_JWK_SET_URI:http://localhost:8180/realms/unilearn/protocol/openid-connect/certs}
```

`issuer-uri` est la valeur attendue du claim `iss`. `jwk-set-uri` indique où lire les clés publiques qui vérifient la signature.

## Étape 5 — Classes de configuration

| Service | Classe | Rôle |
|---|---|---|
| MS2 (servlet) | `config/SecurityConfig.java` | `@EnableWebSecurity`, `SecurityFilterChain` : règles par rôle, resource server JWT |
| Gateway (réactive) | `security/SecurityConfig.java` | `@EnableWebFluxSecurity`, `SecurityWebFilterChain` : tout exige un jeton, sauf actuator, swagger, fallback |

Règles de MS2 :

| Requête | Rôle exigé |
|---|---|
| `DELETE /api/**` | ADMIN |
| `POST /api/quizzes/{id}/submit`, `POST /api/attempts/{id}/disputes`, `GET /api/quizzes/my-courses` | STUDENT |
| `POST /api/quizzes`, `POST /api/quizzes/{id}/questions`, `PUT /api/quizzes/**`, `GET /api/quizzes/{id}/report`, `GET /api/quizzes/{id}/results` | TEACHER |
| autres lectures | tout utilisateur connecté |
| `/actuator/**`, Swagger, `/h2-console`, `/demo-stubs/ms1|ms3|ms4/**` | public |

ADMIN est aussi accepté partout.

## Étape 6 — Rôles Keycloak → rôles Spring

Keycloak met les rôles dans `realm_access.roles`, Spring attend `ROLE_...`. La conversion est faite par `config/KeycloakRoleConverter.java` (MS2) et `SecurityConfig.realmRoles` (gateway) :

```
"realm_access": { "roles": ["STUDENT"] }   ->   ROLE_STUDENT   ->   hasRole("STUDENT") fonctionne
```

Le nom de l'utilisateur authentifié est `preferred_username` (ex. `etu-001`).

## Étape 7 — Propager le jeton

**Appels synchrones (Feign)** : `config/FeignConfig.java` ajoute le jeton de l'utilisateur courant (`SecurityContextHolder` → `JwtAuthenticationToken`) sur chaque appel vers MS1, MS3 et MS4. La gateway transmet l'en-tête `Authorization` aux microservices, et MS5 le relaie à MS2 et MS1.

**Appels asynchrones (RabbitMQ)** : `messaging/RabbitJwtPropagation.java`

- **Publication** : un `RabbitTemplateCustomizer` ajoute l'en-tête AMQP `Authorization: Bearer <jeton>` à chaque message. Par exemple, `quiz.completed` emporte le jeton de l'étudiant qui a soumis le quiz.
- **Réception** : un conseil (*advice*) placé autour des `@RabbitListener` lit cet en-tête et **vérifie** le jeton (signature + `iss`). Il le met ensuite dans le `SecurityContext` le temps du traitement, puis l'efface. Le listener s'exécute ainsi au nom de l'utilisateur, et un appel Feign fait depuis le listener emporte le même jeton.
- **Jeton absent, expiré ou invalide** : le message est quand même traité, sans identité utilisateur, et le cas est journalisé.
- La durée de vie des jetons est réglée à 30 min dans le realm, pour laisser le temps aux messages d'être traités.

**MS5 (Node.js)** :

- il lit l'en-tête `Authorization` des messages reçus (journal : `quiz.completed recu (jeton de etu-001)`) ;
- il ajoute le jeton de la requête HTTP aux messages qu'il publie (`duel.finished publie avec le jeton de etu-001`).

## Étape 8 — Le claim `iss` (le piège)

Un service n'accepte un jeton que si son `iss` correspond à `issuer-uri`. Le problème :

- depuis le PC, on demande le jeton à `localhost:8180` ;
- dans le réseau Docker, les services joignent Keycloak par `keycloak:8080`.

Sans précaution, `iss` changerait selon l'adresse utilisée.

Solution retenue : **fixer l'émetteur dans Keycloak** (`docker-compose.yml`) :

```yaml
KC_HOSTNAME: http://localhost:8180            # iss toujours = http://localhost:8180/realms/unilearn
KC_HOSTNAME_BACKCHANNEL_DYNAMIC: "true"       # les conteneurs peuvent quand même appeler keycloak:8080
```

Dans les conteneurs :

- `KEYCLOAK_ISSUER_URI` reste `http://localhost:8180/realms/unilearn` ; c'est la valeur comparée au claim `iss` ;
- `KEYCLOAK_JWK_SET_URI` vaut `http://keycloak:8080/.../certs` ; c'est l'adresse où les clés sont téléchargées.

Il n'y a pas besoin de modifier le fichier `hosts`. L'autre solution du guide, ajouter `127.0.0.1 keycloak` dans `C:\Windows\System32\drivers\etc\hosts` puis demander les jetons à `keycloak:8080`, marche aussi, mais elle demande les droits administrateur.

## Étape 9 — Obtenir un jeton et tester les droits

**Jeton** :

- dans IntelliJ : [`quiz-service/requests.http`](quiz-service/requests.http), section « SECURITE KEYCLOAK ». Les 4 requêtes enregistrent `{{tokenEtu}}`, `{{tokenEtu2}}`, `{{tokenProf}}` et `{{tokenAdmin}}` ;
- en PowerShell : `.\keycloak\get-token.ps1 etu-001 password`. Le jeton est copié dans le presse-papiers, et le script affiche `iss` et les rôles.

**Résultats attendus** (section « SECURITE - tester les droits » de `requests.http`) :

| Test | Appel | Attendu |
|---|---|---|
| S-1 / S-2 | sans jeton, sur MS2 ou via la gateway | 401 |
| S-3 | jeton invalide | 401 |
| S-4 | STUDENT, `GET /api/quizzes` via la gateway | 200 |
| S-5 | STUDENT, `POST /api/quizzes` | 403 |
| S-6 | STUDENT, rapport enseignant | 403 |
| S-7 | TEACHER, `DELETE /api/quizzes/{id}` | 403 |
| S-8 | ADMIN, `DELETE /api/quizzes/{id}` | 204 |
| S-9 | STUDENT, `GET /api/quizzes/my-courses` | 200 : le jeton est relayé à MS1 par Feign |
| S-10 | etu-002 soumet le quiz 2 | `quiz.completed` porte l'en-tête `Authorization` (RabbitMQ › Queues › `demo.quiz-completed` › Get messages) ; console MS5 : `jeton de etu-002` |
| S-11 | événement publié avec le jeton de prof-001 | console MS2 : `message claim.resolved traite pour le compte de prof-001 [ROLE_TEACHER]` |

**Tests automatiques** :

- **MS2** : `QuizSecurityTest` (401, 403, 201 et 204 selon le rôle), `KeycloakRoleConverterTest` et `RabbitJwtPropagationTest` (en-tête ajouté à la publication, identité restaurée puis effacée à la réception, jeton invalide ignoré).
- **Gateway** : `ApiGatewayApplicationTests` (401 sans jeton ; circuit breaker avec jeton simulé).
- **MS5** : `npm test`, 18 tests.
