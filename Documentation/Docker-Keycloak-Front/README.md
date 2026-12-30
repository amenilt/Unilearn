# Docker, docker-compose, Keycloak et front Angular - UniLearn (Mohamed Rhouma, MS3)

## 1. Une image Docker par microservice

| Service | Dossier / Dockerfile | Image | Base |
|---|---|---|---|
| Eureka | `eureka-server/Dockerfile` | `unilearn-eureka:1.0` | eclipse-temurin:17-jre + jar |
| API Gateway | `api-gateway/Dockerfile` | `unilearn-gateway:1.0` | eclipse-temurin:17-jre + jar |
| MS3 Reclamations | `ms3-reclamations/Dockerfile` | `unilearn-ms3-reclamations:1.0` | eclipse-temurin:17-jre + jar |
| MS1 Cours (test) | `ms1-cours/Dockerfile` | `unilearn-ms1-cours:1.0` | eclipse-temurin:17-jre + jar |
| MS-ETUDIANTS (test) | `ms-etudiants/Dockerfile` | `unilearn-ms-etudiants:1.0` | eclipse-temurin:17-jre + jar |
| MS5 Duels (Node.js) | `ms5-duels/Dockerfile` | `unilearn-ms5-duels:1.0` | node:20-alpine |
| Front Angular | `unilearn-front/Dockerfile` | `unilearn-front:1.0` | node:20 (build) puis nginx:alpine |

Les jars sont generes par `mvn clean package`, puis copies dans l'image (`COPY target/*.jar app.jar`).

## 2. docker-compose.yml (racine du projet)

| Exigence | Comment |
|---|---|
| Chaque microservice a sa base | MS3 -> **MySQL** (`mysql-reclamations`), MS1 -> **PostgreSQL** (`postgres-cours`), MS-ETUDIANTS -> **PostgreSQL** (`postgres-etudiants`), MS5 -> **MongoDB** (`mongo-duels`) |
| Meme reseau | tous les conteneurs sont sur `unilearn-net` et se trouvent par leur nom (`eureka`, `ms3`, `keycloak`...) |
| Un volume par conteneur | bases : donnees (`mysql-reclamations-data`...) ; microservices : logs (`ms3-logs`...) ; Keycloak, RabbitMQ, front : leurs volumes |
| Ordre de demarrage | `depends_on` avec `condition: service_healthy` + `healthcheck` sur chaque conteneur : bases / RabbitMQ / Keycloak / Eureka -> MS1, MS-ETUDIANTS -> MS3, MS5 -> Gateway -> front |
| Communication | synchrone : Feign MS3 -> MS1 / MS-ETUDIANTS, HTTP MS5 -> MS3 ; asynchrone : RabbitMQ MS3 <-> MS5 ; Gateway : seule entree du front |

```
docker compose up -d --build     # tout lancer
docker compose ps                # etat (healthy)
docker compose down              # tout arreter (les volumes gardent les donnees)
```

## 3. Securite Keycloak

- Conteneur `keycloak` (port **8180**), realm **unilearn** importe au demarrage depuis `keycloak/realm-export.json`.
- Roles : **STUDENT**, **TEACHER**, **ADMIN**. Comptes : `etu-001` / `password`, `etu-002` / `password`, `ens-010` / `password`, `admin` / `admin`.
- Clients : `unilearn-front` (public, utilise par Angular) et `gateway` (secret `gateway-secret`, flux Client Credentials de l'atelier).
- **Gateway** (WebFlux) : OAuth2 Resource Server, toute requete sans jeton valide -> **401**.
- **MS3** (servlet) : OAuth2 Resource Server + roles Keycloak convertis en `ROLE_...` ; changer un statut / voir un dossier : TEACHER ou ADMIN (sinon **403**), supprimer : ADMIN.
- **Propagation du jeton** dans les appels Feign (`FeignAuthConfig`).

Obtenir un jeton avec Postman ou curl :
```
POST http://localhost:8180/realms/unilearn/protocol/openid-connect/token
grant_type=password & client_id=unilearn-front & username=etu-001 & password=password
```

## 4. Front Angular (`unilearn-front/`)

- Connexion Keycloak, mes reclamations, nouvelle reclamation (liste des cours de MS1), traitement par l'enseignant
  (changement de statut -> message RabbitMQ vers MS5, dossier etudiant), duels / badges / notifications (MS5).
- Le front appelle **uniquement `/api/...`** : Nginx du conteneur front redirige `/api` vers `http://gateway:8090`.
- Conteneur `front` : **http://localhost:4300**

## 5. Docker Hub

```
docker login                                   (ou Docker Desktop -> Sign in)
powershell -ExecutionPolicy Bypass -File docker-push.ps1 -User <nom_docker_hub>
```
