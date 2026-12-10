# Atelier n°6 – Implémentation « API Gateway » (UniLearn)

**Mohamed Rhouma** – 4SSA16 – Module AWD – 2026/2027

L'atelier est réalisé sur mon projet UniLearn. Les services de l'énoncé sont remplacés par les miens :

| Énoncé | Mon projet | Nom Eureka | Instances |
|---|---|---|---|
| Candidat | **MS3 Réclamations** (Spring Boot + H2) | `ms3-reclamations` | 8083, 8093 |
| Job | **MS5 Duels et Badges** (Node.js) | `ms5-duels` | 8085, 8095 |
| Gateway (8085 dans l'énoncé) | **api-gateway** | `api-gateway` | **8090** |

Pourquoi le port 8090 : sur ma machine, 8080 est déjà pris par Oracle (TNS Listener) et 8085 par MS5.

```
                  Client (navigateur, Postman, front)
                               │
                               ▼
                   ┌───────────────────────┐        ┌──────────────┐
                   │  API Gateway  :8090   │◄──────►│ Eureka :8761 │
                   │  routes + LB + CB     │ registre└──────▲───────┘
                   └──────┬──────────┬─────┘                │ enregistrement
          /api/claims/**  │          │  /api/duels/**, /api/badges/** ...
          lb://ms3-...    │          │  lb://ms5-duels
            (Random)      ▼          ▼   (Round Robin)
               ┌─────────────┐   ┌─────────────┐
               │ MS3 :8083   │   │ MS5 :8085   │
               │ MS3 :8093   │   │ MS5 :8095   │
               └─────────────┘   └─────────────┘
```

---

## Partie 1 – Projet API Gateway

Le projet `api-gateway/` a deux starters : `spring-cloud-starter-gateway` et `spring-cloud-starter-netflix-eureka-client`, avec Spring Boot 3.5.6 et Spring Cloud 2025.0.0. La classe `GatewayApplication` porte `@EnableDiscoveryClient`.

Vérification : la Gateway apparaît dans le dashboard Eureka sous le nom **API-GATEWAY** (capture `eureka-avec-gateway.png`).

> `@EnableEurekaClient`, cité dans l'énoncé, n'existe plus depuis Spring Cloud 2022 : on utilise `@EnableDiscoveryClient`.

## Partie 2 – Configuration statique

La Gateway pointe directement sur l'adresse du microservice, sans Eureka. On l'active avec le profil `static` : `--spring.profiles.active=static`.

- **Méthode 1 (classe)** : `config/GatewayRoutesConfig.staticRoutes()` utilise un `RouteLocator` avec `.uri("http://localhost:8083")` pour MS3 et `.uri("http://localhost:8085")` pour MS5.
- **Méthode 2 (fichier)** : `application-static.properties` contient `routes[0].uri=http://localhost:8083` et `predicates[0]=Path=/api/claims/**`.

**Résultat observé** (Gateway statique lancée sur le port 8091) : 6 appels à MS3 répondent tous depuis **8083**, et 4 appels à MS5 tous depuis **8085**. La 2e instance n'est jamais utilisée et le registre Eureka n'est pas consulté.

> Remarque : depuis Spring Cloud 2025.0, le préfixe des propriétés devient `spring.cloud.gateway.server.webflux.routes[...]` (l'ancien `spring.cloud.gateway.routes[...]` est déprécié).

## Partie 3 – Configuration dynamique avec Eureka

- **Méthode 1 (classe)** : `GatewayRoutesConfig.dynamicRoutes()` utilise `.uri("lb://ms5-duels")`.
- **Méthode 2 (fichier)** : `application.properties` contient `routes[0].uri=lb://ms3-reclamations`.

`lb://` demande à Eureka la liste des instances **UP** du service, puis Spring Cloud LoadBalancer en choisit une.

### Question 2.a – Visualiser le routage
Ces lignes sont ajoutées dans `application.properties` :
```properties
logging.level.org.springframework.cloud.gateway=DEBUG
logging.level.reactor.netty.http.client=DEBUG
```
J'ai aussi ajouté un filtre global, `filter/LoadBalancerLogFilter`, qui écrit une ligne lisible par requête : route utilisée et instance choisie. Exemple :
```
UNILEARN-LB : GET /api/duels/hello -> route=DUELS -> instance localhost:8095
```

### Question 2.b – Algorithme utilisé par défaut → **Round Robin**
MS5 n'a aucune configuration particulière. Sur 10 appels à `GET http://localhost:8090/api/duels/hello` :
```
8095 8085 8095 8085 8095 8085 8095 8085 8095 8085
```
Les instances sont choisies **à tour de rôle, en alternance stricte** : c'est l'algorithme **Round Robin** (classe `RoundRobinLoadBalancer`), appliqué par défaut par Spring Cloud LoadBalancer.
Preuve : `logs-q2b-round-robin-ms5.txt` et `logs-q2b-round-robin.png`.

### Question 3 – Autres algorithmes et algorithme Random sur MS3 seulement

**Algorithmes existants :**

| Algorithme | Principe | Disponible dans |
|---|---|---|
| **Round Robin** | chaque instance à tour de rôle (par défaut) | Spring Cloud LoadBalancer |
| **Random** | instance tirée au hasard | Spring Cloud LoadBalancer (`RandomLoadBalancer`) |
| Weighted | répartition selon un poids par instance (métadonnée `weight`) | Spring Cloud LoadBalancer (`withWeighted()`) |
| Zone Preference | préfère les instances de la même zone | Spring Cloud LoadBalancer (`withZonePreference()`) |
| Health-check | ne garde que les instances qui répondent au health check | Spring Cloud LoadBalancer (`withHealthChecks()`) |
| Same instance / Sticky session | renvoie le même client vers la même instance (cookie) | Spring Cloud LoadBalancer (`withSameInstancePreference()`, `withRequestBasedStickySession()`) |
| Weighted Response Time | plus de trafic vers les instances les plus rapides | Netflix Ribbon (historique) |
| Zone Avoidance, Best Available, Availability Filtering | évite les zones ou instances en difficulté, ou les plus chargées | Netflix Ribbon (historique) |

**Configuration de Random pour MS3 uniquement** (`config/LoadBalancerConfig` + `config/Ms3RandomLoadBalancerConfig`) :
```java
@Configuration
@LoadBalancerClient(name = "ms3-reclamations", configuration = Ms3RandomLoadBalancerConfig.class)
public class LoadBalancerConfig { }

// SANS @Configuration : sinon elle s'appliquerait à tous les services
public class Ms3RandomLoadBalancerConfig {
    @Bean
    public ReactorLoadBalancer<ServiceInstance> randomLoadBalancer(Environment environment,
                                                                   LoadBalancerClientFactory factory) {
        String name = environment.getProperty(LoadBalancerClientFactory.PROPERTY_NAME);
        return new RandomLoadBalancer(factory.getLazyProvider(name, ServiceInstanceListSupplier.class), name);
    }
}
```
**Résultat**, sur 12 appels à `GET http://localhost:8090/api/claims/hello` :
```
8083 8083 8093 8083 8093 8083 8083 8093 8083 8093 8083 8093
```
L'ordre est irrégulier : la même instance peut répondre plusieurs fois de suite (8083 8083). C'est **Random**. Au même moment, MS5 continue d'alterner strictement : la stratégie s'applique **uniquement** à `ms3-reclamations`.
Preuve : `logs-q3-random-ms3.txt` et `logs-q3-random.png`.

Pour revenir au Round Robin sur MS3 : `--unilearn.lb.random=false`.

### Statique ou dynamique ?
| | Statique (`http://localhost:8083`) | Dynamique (`lb://ms3-reclamations`) |
|---|---|---|
| Eureka | non utilisé | obligatoire |
| Instances | une seule (adresse en dur) | toutes les instances UP |
| Load balancing | non | oui (Round Robin ou Random) |
| Si l'adresse change | la Gateway ne trouve plus le service | transparent |
| Usage | tests, démo rapide | production, multi-instances |

## Partie 4 – Documentation (OpenAPI / Swagger) et tests

1. **springdoc** est ajouté à MS3 (`springdoc-openapi-starter-webmvc-ui` 2.8.9). La version 2.5.0 de l'énoncé est trop ancienne pour Spring Boot 3.5.
2. **Le contrôleur MS3 est annoté** avec `@Tag(name = "Reclamations")`, et chaque route avec `@Operation` et `@ApiResponse` (201, 400, 404, 409).
3. **Documentation par microservice** :
   - MS3 : http://localhost:8083/swagger-ui.html et http://localhost:8083/v3/api-docs
   - MS5 (Node.js, sans springdoc) : spécification OpenAPI écrite dans `ms5-duels/src/openapi.js`, servie sur http://localhost:8085/v3/api-docs
4. **Portail unifié sur la Gateway** : http://localhost:8090/swagger-ui.html, avec la liste déroulante « MS3 Reclamations » / « MS5 Duels et Badges ».
   - La Gateway utilise `springdoc-openapi-starter-webflux-ui`, car elle est réactive.
   - Les routes `/reclamations/v3/api-docs` et `/duels/v3/api-docs` sont réécrites vers `/v3/api-docs` de chaque service (`RewritePath`).
   - Les deux documentations déclarent le serveur relatif `/`. Ainsi, **« Try it out » dans le portail passe par la Gateway**.
5. **Postman** : la collection `Atelier_API_Gateway.postman_collection.json` contient 14 requêtes, toutes vers `http://localhost:8090`, avec au moins une requête par microservice et des tests de statut automatiques. Elle a été testée.

Captures : `swagger-gateway-ms3.png`, `swagger-gateway-ms5.png`.

## Bonus – Circuit Breaker (Resilience4j)

Le filtre `CircuitBreaker` est placé sur la route MS3, avec un repli vers `/fallback/reclamations` (`fallback/FallbackController`). Réglages : fenêtre de 4 appels, minimum 2 appels, 50 % d'échecs, 15 s en état OPEN.

**Test** (les 2 instances MS3 arrêtées, puis redémarrées) :
```
Etat initial : CLOSED            -> 200 {"service":"MS3-RECLAMATIONS","port":"8083"}
-- arrêt de MS3
Appel 1 : 503 en 2,1 s  -> repli "Service Reclamations temporairement indisponible"   circuit = OPEN
Appel 2 : 503 en 0,03 s -> repli (MS3 n'est même plus appelé)                         circuit = OPEN
...                                                                                     refusés = 5
-- redémarrage de MS3, attente de 15 s
Appel   : 200  -> circuit = HALF_OPEN
Appel   : 200  -> circuit = CLOSED
```
Quand le circuit est OPEN, la Gateway répond **immédiatement** avec le repli : 0,02 s au lieu de 2 s. Elle protège ainsi le système et ne sollicite plus le service en panne. État consultable sur http://localhost:8090/actuator/circuitbreakers.

> Remarque : la syntaxe courte de l'énoncé, `CircuitBreaker=name=candidatCB,fallbackUri=...`, est mal interprétée par Spring Cloud Gateway 4.3 : le circuit s'appelle alors littéralement `name=candidatCB` et le repli n'est pas appliqué. J'utilise donc la syntaxe étendue :
> ```properties
> spring.cloud.gateway.server.webflux.routes[0].filters[0].name=CircuitBreaker
> spring.cloud.gateway.server.webflux.routes[0].filters[0].args.name=reclamationsCB
> spring.cloud.gateway.server.webflux.routes[0].filters[0].args.fallbackUri=forward:/fallback/reclamations
> ```

---

## Lancement dans IntelliJ

1. **Eureka** : lancer `EurekaApplication` (port 8761).
2. **MS3** : lancer `ReclamationApplication` (8083), plus une copie de la configuration avec `--server.port=8093`.
3. **MS5** : dans le terminal, `cd ms5-duels`, puis `npm start` (8085) et, dans un 2e onglet, `$env:PORT=8095; npm start`.
4. **Gateway** : clic droit sur `api-gateway/pom.xml` → **Add as Maven Project**, puis lancer `GatewayApplication` (8090).
   - Mode statique : ajouter `--spring.profiles.active=static` dans les *Program arguments*.
5. Ouvrir http://localhost:8090/swagger-ui.html, puis importer la collection dans Postman.

## Livrables (`docs/atelier-6-gateway/`)

| Livrable | Fichier |
|---|---|
| Q2.b : logs Round Robin | `logs-q2b-round-robin-ms5.txt`, `logs-q2b-round-robin.png` |
| Q3 : logs Random sur MS3 | `logs-q3-random-ms3.txt`, `logs-q3-random.png` |
| Partie 4 : portail Swagger unifié | `swagger-gateway-ms3.png`, `swagger-gateway-ms5.png` |
| Partie 4 : collection Postman | `Atelier_API_Gateway.postman_collection.json` |
| Gateway dans Eureka, routes, Circuit Breaker | `eureka-avec-gateway.png`, `gateway-routes.png`, `circuit-breakers.png` |
