# MS6 Final Individual Evaluation Checklist

**Status date:** 2026-12-31  
**Official-source caveat:** Blackboard and Gmail have not been accessed. Exact professor scenarios, deadlines and rubric wording remain UNKNOWN.

| Criterion | Evidence in checkout | State | Remaining action |
|---|---|---|---|
| MS6 service implementation | FastAPI app, Dockerfile, port 8086 | IMPLEMENTED | Confirm current Docker/runtime in approved isolated validation |
| Code/API quality | Pydantic schemas, typed clients, error responses, dependencies | TESTED | Reconcile with official rubric |
| Direct Swagger/OpenAPI | `/docs`, `/openapi.json`; OpenAPI example/security test | TESTED | Runtime not currently verified |
| Documentation through API Gateway | New MS6 Gateway Swagger endpoints and transformed schema | TESTED locally | Verify at `/api/ai/v1/docs` through a live Gateway; do not change Gateway/MS1 without explicit approval |
| PostgreSQL persistence | Models, repositories, Alembic `0001`–`0005` | IMPLEMENTED | Live current database state UNKNOWN; validate only on isolated MS6 database |
| RabbitMQ asynchronous processing | Three task types, consumer, retry, DLQ | TESTED; historical LIVE evidence exists | Repeat API → broker → PostgreSQL flow when isolated stack is approved and available |
| Keycloak authentication | RS256/JWKS/issuer/subject/roles | TESTED with local keys/mocks | Real existing student token and live verification required |
| Task ownership | Subject-scoped repository read and simulated second-student `404` test | TESTED in TestClient | Verify with two existing valid identities; no credential changes |
| MS6 → MS1 synchronous flow | Catalog/enrollment/content clients and contract tests | PARTIALLY VERIFIED | Live MS1 validation only if its existing runtime can be used without modification |
| MS1 → MS6 Rabbit flow | No code found | NOT IMPLEMENTED | Requirement UNKNOWN; wait for official contract |
| Professor’s exact real-time scenarios | Source materials unavailable | UNKNOWN | Provide Blackboard instructions/email thread |
| Contribution | `8e1a113` MS6 MVP commit; substantial local changes | EVIDENCE EXISTS | Review local diff; no commit/push made |
| Technical question responses | French Q&A draft | PREPARED | Add exact professor questions after email/Blackboard review |
| Added educational value | Cited assistant, explainable ranking/risk, learning paths, async jobs | IMPLEMENTED | Match presentation to official rubric/scenarios |

## Before the individual demonstration

- [ ] Provide the Blackboard project materials, latest announcements and evaluation rubric.
- [ ] Provide the original professor email thread with sender/date/context.
- [ ] Confirm the exact professor-requested live scenarios and expected outcomes.
- [ ] Confirm Docker and isolated project/port status before starting anything.
- [ ] Use only existing valid student test tokens; do not reset or create credentials.
- [ ] Verify three async workflows, task persistence, status polling and two-student ownership in isolated MS6 infrastructure.
- [ ] Verify Gateway Swagger and protected API routing live; record only non-secret evidence.
- [ ] Keep MS1 source, configuration, database, containers and migrations untouched.
- [ ] Rehearse limitations honestly: no MS1 → MS6 Rabbit path, no transactional outbox, and submitted scores are not verified against MS2.
- [ ] Review the pre-existing local Git changes before deciding any future contribution action.

No official scenario or live demonstration is marked complete without source or runtime evidence.
