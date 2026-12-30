# Notification Service

Microservice qui reçoit les notifications du forum (MS4) :

- en **synchrone** par **OpenFeign** (Chapitre 6) : MS4 appelle `POST /api/notifications` quand une réponse est ajoutée à une question ;
- en **asynchrone** par **RabbitMQ** (Chapitre 7) : MS4 publie un message texte dans la queue `forumQueue` à chaque nouvelle question, et `ForumEventConsumer` le consomme.

## Technologies

- Spring Boot 3.5 / Java 17
- Spring Data JPA et H2 (en mémoire : `jdbc:h2:mem:notification_db`, console `http://localhost:8095/h2-console`)
- Spring AMQP (`spring-boot-starter-amqp`)
- Eureka Client (nom : `notification-service`), Config Client (optionnel), Actuator
- springdoc-openapi (Swagger)

## Structure

```text
com.unilearn.notification
├── NotificationServiceApplication.java   @EnableDiscoveryClient
├── config/RabbitMQConfig.java            queue durable "forumQueue"
├── config/OpenApiConfig.java
├── consumer/ForumEventConsumer.java      @RabbitListener(queues = "forumQueue")
├── controller/NotificationController.java
├── dto/NotificationDtos.java             NotificationRequest / NotificationResponse
├── entity/Notification.java              + NotificationType, NotificationChannel
├── exception/                            404 et 400 (ProblemDetail)
├── repository/NotificationRepository.java
└── service/NotificationService.java
```

## Entité `Notification`

| Champ | Type | Remarque |
|---|---|---|
| `id` | Long | Clé primaire |
| `recipientId` | String | Utilisateur destinataire, ou `all` pour une diffusion |
| `type` | `NEW_QUESTION` / `NEW_ANSWER` | Événement du forum |
| `channel` | `FEIGN` / `RABBITMQ` | Canal par lequel la notification est arrivée |
| `message` | String | Texte de la notification |
| `questionId` | String | Question concernée dans MS4 (optionnel) |
| `read` | boolean | Lue ou non |
| `createdAt` | Instant | Date de création |

## API REST (`/api/notifications`)

| Méthode | Chemin | Description |
|---|---|---|
| POST | `/api/notifications` | Créer une notification (appelé par MS4 via Feign) — 201 |
| GET | `/api/notifications` | Toutes les notifications |
| GET | `/api/notifications/{id}` | Une notification — 404 si inconnue |
| GET | `/api/notifications/user/{userId}` | Notifications de l'utilisateur + celles diffusées à `all` |
| PATCH | `/api/notifications/{id}/read` | Marquer comme lue |
| DELETE | `/api/notifications/{id}` | Supprimer — 204 |

Swagger : `http://localhost:8095/swagger-ui.html` (ou entrée **Notifications** du Swagger unifié de la Gateway).

## Lancer

Prérequis : RabbitMQ démarré (`localhost:5672`, `guest`/`guest`) et Eureka (8761).

```powershell
mvn -f backend/pom.xml -pl services/notification-service -am spring-boot:run
```

Démarrer ce service **avant** MS4 pour que la queue `forumQueue` soit déclarée.

## Test asynchrone

1. Arrêter notification-service.
2. Créer une question dans MS4 (`POST http://localhost:8084/api/questions`).
3. Dans http://localhost:15672 → *Queues and Streams* → `forumQueue` : 1 message **Ready**.
4. Redémarrer notification-service : la console affiche `NOUVELLE NOTIFICATION` et le compteur Ready revient à 0.

## Sécurité Keycloak (Chapitre 8)

- OAuth2 Resource Server (`security/SecurityConfig`, `security/KeycloakRoleConverter`).
- `POST /api/notifications` : tout utilisateur connecté (MS4 l'appelle avec le jeton de l'utilisateur) ; `GET /api/notifications/user/{userId}` : soi-même, ou `TEACHER`/`ADMIN` ; `GET /api/notifications` et `DELETE` : `ADMIN`.
- `ForumEventConsumer` vérifie le jeton reçu dans l'en-tête AMQP `Authorization` (signature, expiration, `iss`). Sans jeton valide, le message est rejeté.
- Champ `triggeredBy` : utilisateur Keycloak à l'origine de la notification.

## Docker

- `Dockerfile` (jar + `eclipse-temurin:17-jre`) ; dans `docker-compose.yml`, profil `docker` : base PostgreSQL `postgres-notification` (volume `postgres-notification-data`).

## Tests

```powershell
mvn -f backend/pom.xml -pl services/notification-service test
```

`NotificationServiceTest` vérifie : notification Feign personnelle (`triggeredBy`), message RabbitMQ avec jeton valide enregistré comme diffusion, message sans jeton ou avec jeton invalide rejeté, conversion des rôles Keycloak, 404 sur une notification inconnue.
