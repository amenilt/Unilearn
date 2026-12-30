Salut l'équipe 👋

J'ai préparé la **plateforme commune** pour le travail d'équipe, sur la branche **`integration`** :
Eureka, API Gateway, Keycloak (realm `unilearn`), RabbitMQ, docker-compose, Prometheus + Grafana
et le front Angular.

✅ Vos services ont déjà leur place :
- routes dans la Gateway (`/api/courses`, `/api/quizzes`, `/api/forum/questions`) ;
- service + base de données dans le docker-compose (profil `equipe`) ;
- un onglet vide pour chacun dans le front.

J'ai testé avec vos codes actuels de MS2 et MS4 : ils s'inscrivent dans Eureka et répondent via la Gateway. 👍

👉 Ce qu'il vous reste à faire, c'est **votre partie individuelle**, puis suivre
`Documentation/Integration/GUIDE-INTEGRATION.md` :
1. garder votre nom Eureka (`ms1-cours`, `quiz-service`, `ms4-forum`) ;
2. ajouter un Dockerfile (le modèle est dans le dossier) ;
3. (recommandé) la sécurité Keycloak : copier-coller expliqué dans le guide ;
4. remplir votre onglet dans le front ;
5. faire une Pull Request vers `integration`.

Si vous bloquez, dites-moi.
