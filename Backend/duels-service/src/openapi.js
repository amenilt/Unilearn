// Documentation OpenAPI 3 de MS5 (ecrite a la main : pas de springdoc en Node.js).
// Servie sur GET /v3/api-docs, et agregee par la Gateway sous /duels/v3/api-docs.
const json = (schema) => ({ 'application/json': { schema } });
const ok = (description, schema) => ({ description, content: json(schema || { type: 'object' }) });
const err = (description) => ({ description, content: json({ $ref: '#/components/schemas/Error' }) });
const idParam = { name: 'id', in: 'path', required: true, schema: { type: 'integer' } };

module.exports = {
  openapi: '3.0.3',
  info: {
    title: 'UniLearn - MS5 Duels et Badges',
    version: '1.0.0',
    description: 'Microservice partage (Node.js / Express). Duels entre etudiants, points, badges, notifications. ' +
      'Les questions viennent de MS2-QUIZ via Eureka, ou du champ "questions" en mode demo.',
  },
  // URL relative : depuis le portail de la Gateway, "Try it out" passe par la Gateway
  servers: [{ url: '/', description: 'Serveur courant (Gateway ou instance)' }],
  // via la Gateway, chaque appel exige le jeton JWT de Keycloak (bouton Authorize)
  security: [{ bearerAuth: [] }],
  tags: [{ name: 'Duels' }, { name: 'Badges' }, { name: 'Classement et notifications' }],
  paths: {
    '/api/duels/hello': { get: { tags: ['Duels'], summary: "Port de l'instance qui repond", responses: { 200: ok('Instance') } } },
    '/api/duels': {
      get: {
        tags: ['Duels'], summary: 'Lister les duels',
        parameters: [
          { name: 'userId', in: 'query', schema: { type: 'string' } },
          { name: 'status', in: 'query', schema: { type: 'string', enum: ['PENDING', 'IN_PROGRESS', 'FINISHED'] } },
        ],
        responses: { 200: ok('Duels', { type: 'array', items: { $ref: '#/components/schemas/Duel' } }) },
      },
      post: {
        tags: ['Duels'], summary: 'Defier un etudiant',
        requestBody: { required: true, content: json({ $ref: '#/components/schemas/DuelRequest' }) },
        responses: { 201: ok('Duel cree', { $ref: '#/components/schemas/Duel' }), 400: err('Requete invalide'), 503: err('MS2-QUIZ indisponible') },
      },
    },
    '/api/duels/{id}': {
      get: { tags: ['Duels'], summary: 'Detail d\'un duel', parameters: [idParam], responses: { 200: ok('Duel', { $ref: '#/components/schemas/Duel' }), 404: err('Duel introuvable') } },
      delete: { tags: ['Duels'], summary: 'Supprimer un duel', parameters: [idParam], responses: { 204: { description: 'Supprime' }, 404: err('Duel introuvable') } },
    },
    '/api/duels/{id}/accept': {
      post: { tags: ['Duels'], summary: 'Accepter un duel', parameters: [idParam], responses: { 200: ok('Duel IN_PROGRESS'), 404: err('Duel introuvable'), 409: err('Duel deja accepte ou termine') } },
    },
    '/api/duels/{id}/answer': {
      post: {
        tags: ['Duels'], summary: 'Repondre a une question du duel', parameters: [idParam],
        requestBody: { required: true, content: json({ $ref: '#/components/schemas/AnswerRequest' }) },
        responses: { 200: ok('Reponse enregistree'), 400: err('Participant ou question invalide'), 404: err('Duel introuvable'), 409: err('Duel non en cours ou question deja repondue') },
      },
    },
    '/api/badges': {
      get: { tags: ['Badges'], summary: 'Lister les badges', responses: { 200: ok('Badges', { type: 'array', items: { $ref: '#/components/schemas/Badge' } }) } },
      post: { tags: ['Badges'], summary: 'Creer un badge', requestBody: { required: true, content: json({ $ref: '#/components/schemas/Badge' }) }, responses: { 201: ok('Badge cree'), 400: err('code et name obligatoires') } },
    },
    '/api/badges/{userId}': {
      get: { tags: ['Badges'], summary: 'Badges d\'un etudiant', parameters: [{ name: 'userId', in: 'path', required: true, schema: { type: 'string' } }], responses: { 200: ok('Badges obtenus') } },
    },
    '/api/leaderboard': { get: { tags: ['Classement et notifications'], summary: 'Classement par points', responses: { 200: ok('Classement') } } },
    '/api/notifications/{userId}': {
      get: { tags: ['Classement et notifications'], summary: 'Notifications d\'un etudiant', parameters: [{ name: 'userId', in: 'path', required: true, schema: { type: 'string' } }], responses: { 200: ok('Notifications') } },
    },
  },
  components: {
    securitySchemes: { bearerAuth: { type: 'http', scheme: 'bearer', bearerFormat: 'JWT', description: 'Jeton Keycloak (realm unilearn)' } },
    schemas: {
      Error: { type: 'object', properties: { message: { type: 'string' } } },
      DuelRequest: {
        type: 'object', required: ['challengerId', 'opponentId', 'quizId'],
        properties: {
          challengerId: { type: 'string', example: 'etu-001' },
          opponentId: { type: 'string', example: 'etu-002' },
          quizId: { type: 'integer', example: 1 },
          questions: {
            type: 'array', description: 'Mode demo (MS2 absent) : questions fournies directement',
            items: { type: 'object', properties: { text: { type: 'string' }, options: { type: 'array', items: { type: 'object', properties: { text: { type: 'string' }, correct: { type: 'boolean' } } } } } },
            example: [{ text: "Port par defaut d'Eureka ?", options: [{ text: '8761', correct: true }, { text: '8080' }] }],
          },
        },
      },
      AnswerRequest: { type: 'object', properties: { userId: { type: 'string', example: 'etu-001' }, questionId: { type: 'integer', example: 1 }, optionId: { type: 'integer', example: 11 } } },
      Duel: {
        type: 'object',
        properties: {
          id: { type: 'integer' }, challengerId: { type: 'string' }, opponentId: { type: 'string' }, quizId: { type: 'integer' },
          status: { type: 'string', enum: ['PENDING', 'IN_PROGRESS', 'FINISHED'] }, winnerId: { type: 'string', nullable: true },
        },
      },
      Badge: { type: 'object', properties: { id: { type: 'integer' }, code: { type: 'string', example: 'SPEEDY' }, name: { type: 'string', example: 'Rapide' }, description: { type: 'string' } } },
    },
  },
};
