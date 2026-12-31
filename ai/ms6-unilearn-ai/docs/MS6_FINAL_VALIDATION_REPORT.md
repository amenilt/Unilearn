# MS6 Final Validation Report — 2026-12-31

## 1. Scope, safety and outcome

This report replaces the earlier 2026-12-31 snapshot in this file with the final validation pass performed on branch `sync/unify-main` at `f0c353a`.

- Changes made in this pass are limited to MS6 tests and MS6 documentation under `ai/ms6-unilearn-ai/`.
- No MS1, MS2, MS3, legacy, shared Compose, root `.env`, or other-service source was modified or started.
- No commit, push, `git reset`, `git clean`, `git stash`, `git checkout`, `git revert`, or tracked-file deletion was performed.
- Existing local work outside MS6 (`Backend/cours-service`, `backend/pom.xml`, root `README.md`, `.mcp.json`, etc.) was preserved untouched.
- Every modified file was backed up before editing under `C:\Users\Dell\AppData\Local\Temp\opencode\ms6-final-backups\` (test backups at `20261231-134309`, documentation backups at `20261231-135005`).
- Temporary Keycloak validation identities, their profiles, and the temporary validation container/helper processes were cleaned up after the checks below. No secrets, passwords, or bearer tokens are reproduced in this report.

**Result summary:** MS6 unit/API tests are green after fixing stale test doubles only (`94 passed, 0 failed, 0 skipped`). The current source builds successfully as a separate Docker image and passes health, readiness, Gateway Swagger/OpenAPI, Keycloak JWT authentication and profile-isolation checks through the existing Spring Gateway. Recommendations and asynchronous API submission remain blocked live because MS1 is not running; MS2 quiz insights are additionally required by recommendations and the assistant.

## 2. Automated tests

Command, from `ai/ms6-unilearn-ai` (Python 3.12.6, pytest, RabbitMQ/Eureka disabled for the test process):

```powershell
$env:MS6_EUREKA_SERVER_URL = ''
$env:MS6_RABBITMQ_HOST = ''
$env:MS6_DEMO_MODE = 'false'
& .\.venv\Scripts\python.exe -m pytest -q -p no:cacheprovider
```

### 2.1 Baseline before correction

Observed result: **11 failed, 83 passed in 42.41s** (exit code 1). The failures were stale test doubles/expectations after production code added MS1 enrollment verification for asynchronous tasks and MS2 `/api/quizzes/insights/me` calls for recommendations and the assistant:

| Failing test(s) | Exact cause observed |
|---|---|
| `test_async_analysis.py` — `test_async_api_persists_submission_and_returns_polling_location`, `test_async_api_marks_task_failed_when_publish_is_unavailable`, `test_async_task_status_is_private_to_the_submitting_student` | Async submission now calls `_verify_enrollments` through `get_async_course_catalog` before persisting/publishing. The tests overrode only the broker, so MS6 tried the real MS1 URL and returned `502` instead of the expected `202`, `503`, or ownership flow. |
| `test_profiles_recommendations.py` — three recommendation tests (`...use_profile_and_published_catalog`, `...match_saved_preferences`, `...exclude_courses_the_student_is_enrolled_in`) | The route now calls `get_quiz_insights_client` (`MS2 /api/quizzes/insights/me`); only the MS1 catalog fake was overridden, so MS6 attempted a real MS2 request and returned `502`. |
| `test_profiles_recommendations.py` — `test_recommendations_request_published_ms1_catalog_and_forward_bearer` | Its `fake_urlopen` handled only `/api/courses` and `/api/enrollments/me` and asserted exactly two requests; the new `/api/quizzes/insights/me` request broke the fake. |
| `test_profiles_recommendations.py` — three assistant tests (`...returns_relevant_lesson_excerpt_and_citation`, `...abstains_when_course_has_no_matching_passage`, `test_chat_endpoint_uses_grounded_llm_and_keeps_citations`) | The assistant now calls `get_quiz_insights_client` after MS1 lesson retrieval; only the course-content fake was overridden, causing `502` without MS2. |
| `test_ms1_contracts.py` — `test_assistant_reads_chapters_from_ms1_and_forwards_student_bearer` | The fake returned the MS1 chapter payload to every URL. The new MS2 `/api/quizzes/insights/me?courseId=9` call therefore received the wrong shape and failed validation instead of returning `study_guidance`. |

### 2.2 Test-only corrections (no assertion weakened)

- `tests/test_async_analysis.py`: added `_EnrolledCatalog` (asserts bearer `test-token`, returns enrolled course `101`) and overrode `get_async_course_catalog`. Existing status, persistence, publish-failure and ownership assertions were kept.
- `tests/test_profiles_recommendations.py`: added `FakeQuizInsights` (asserts bearer, returns a `QuizCourseInsight`) and overrode `get_quiz_insights_client` in the affected tests. The fake-upstream recommendation test now serves `/api/quizzes/insights/me` and asserts three requests, all forwarding the bearer, with the third path equal to `/api/quizzes/insights/me`. The assistant test now also asserts exact `study_guidance` content derived from the MS2 insight.
- `tests/test_ms1_contracts.py`: the fake upstream now branches on path, asserts the MS2 `courseId=9` query and returns a matching insight; the test asserts two ordered requests (`/api/courses/9/chapters`, then `/api/quizzes/insights/me`), bearer and `Accept` headers on both, plus the exact `study_guidance` text.

No production code was changed in this pass.

### 2.3 Final result

**94 passed, 0 failed, 0 skipped in 2.01s** (exit code 0). First post-fix run was also `94 passed in 2.48s`, and a final rerun after documentation edits again returned `94 passed in 1.95s`. Counts are stable across runs; duration varies slightly. These are in-memory SQLite/FastAPI TestClient/mock tests; live validation is reported separately below.

## 3. Docker image and runtime checks

- Existing main container `unilearn-ms6-ai-1` remained untouched and healthy on `127.0.0.1:8086`; it still runs the older `unilearn-ms6-ai:latest` image (`sha256:2d42e278...`, built 2026-12-10), which responds `200` on `/docs` and `/openapi.json` but `404` on `/api/v1/docs`.
- Built the current MS6 source into a separate image without touching Compose or the existing container:

```powershell
docker build --progress=plain -t unilearn-ms6-ai:final-validation .
```

  Build exit code `0`; image `sha256:b56626c50973023af17764945024da876884b5a9fabe6902849df9b6c43b78fe`, created 2026-12-31, size `233212307` bytes, tag `unilearn-ms6-ai:final-validation`.
- Started isolated validation container `ms6-final-validation` from that image on `127.0.0.1:18086`, network `unilearn_default`, reusing the running MS6 PostgreSQL (`postgres-ms6`), RabbitMQ (`rabbitmq-ms6`) and Keycloak, with Eureka registration enabled as `MS6-AI/127.0.0.1:ms6-ai:18086` and MS1/MS2 URLs pointed at `host.docker.internal` (no MS1/MS2 started).
- Direct checks on the temporary container:
  - `GET /health/ready` → `200`, body `{"status":"ready","checks":{"database":"ok","rabbitmq":"ok"}}`.
  - `GET /api/v1/docs` → `200`; `GET /api/v1/openapi.json` → `200`.
  - `GET /api/v1/profile/me` without token → `401`.
- Read-only PostgreSQL check on `unilearn-postgres-ms6-1`: Alembic version `0005_async_analysis_tasks`, 6 tables in schema `public`. No database reset or migration rollback was executed.
- After validation, the temporary validation container was stopped/removed and the temporary Gateway/Eureka/Config Java processes launched for this pass were stopped. The built image remains available locally; the pre-existing `unilearn-ms6-ai-1` container was not recreated.

## 4. Live validation through Gateway

Gateway was started for this validation from the existing JAR `backend/platform/gateway/target/gateway-1.0.0-SNAPSHOT.jar` (no Gateway source/config change), with Config Server on `8888`, Eureka on `8761`, and `SERVER_PORT=18080` (port `8080` was occupied by an unrelated application). Eureka registered `MS6-AI` from the temporary validation container. The Gateway route table exposed `ms6-ai-health`, `ms6-ai-api` (plus MS1/MS2 routes left unused). All checks below were executed after Eureka discovery warmed up; initial requests before registry refresh returned `503 No servers available for service: MS6-AI`.

| Check through Gateway `http://127.0.0.1:18080` | Observed result |
|---|---|
| `GET /api/ai/health` | `200`, `{"status":"ok"}` |
| `GET /api/ai/health/ready` | `200`, `{"status":"ready","checks":{"database":"ok","rabbitmq":"ok"}}` |
| `GET /api/ai/v1/docs` | `200`, HTML contains Swagger UI and relative `./openapi.json` |
| `GET /api/ai/v1/openapi.json` | `200`, OpenAPI `3.1.0`, title `UniLearn AI`, `servers` = `/api/ai`, 20 paths, `HTTPBearer` scheme, health paths preserved, sample transformed paths `/v1/profile/me`, `/v1/recommendations/courses`, `/v1/assistant/ask`, `/v1/analysis/tasks/performance`, `/v1/learning-paths`; no `/api/...` paths remain |
| `GET /api/ai/v1/profile/me` without token | `401` with `WWW-Authenticate: Bearer` |
| Real Keycloak JWT (temporary STUDENT user A; `sub` present, expected issuer) `GET /api/ai/v1/profile/me` before write | `404` |
| `PUT /api/ai/v1/profile/me` with synthetic interests/goals/preferences | `200`; returned fields matched submitted values |
| `GET /api/ai/v1/profile/me` as user A after write | `200` |
| `GET /api/ai/v1/profile/me` as second STUDENT user B | `404` (real-token subject isolation) |
| `DELETE /api/ai/v1/profile/me` as user A | `204`; subsequent GET returned `404` |
| `GET /api/ai/v1/recommendations/courses` as user A | `502` (documented MS1 dependency; MS1 not running) |
| `POST /api/ai/v1/analysis/tasks/performance` as user A | `502` (MS1 enrollment verification before queueing; MS1 not running) |

Keycloak validation identities were created temporarily with the `STUDENT` role, used only for these checks, then deleted through the Keycloak Admin API (`204` for each). The realm was verified afterwards to be back to its two original users, `demo-student-1` and `demo-student-2`. Temporary profile data was deleted through the API and verified absent.

## 5. Blockers and limits (not claimed as passed)

1. **MS1 absent (out of scope to start):** live recommendations, assistant content retrieval, all async submissions (`performance`, `failure-risk`, `comprehensive`, `course-progress`, `study-plan`), and learning-path generation/preview that need MS1 cannot complete. Observed live responses for recommendations and async performance were `502`. MS1 enrollment verification now runs before every async task is persisted/published.
2. **MS2 absent (out of scope to start):** recommendations call MS2 `GET /api/quizzes/insights/me` for review recommendations, and the assistant calls it for personalized quiz study guidance. The `course-progress` and `study-plan` async routes also require MS2. Unit tests use fakes for these contracts; live MS2 calls were not exercised. Because MS1 fails first in recommendations, the observed `502` there does not isolate MS2 behavior.
3. **Async RabbitMQ E2E not repeated live:** readiness confirmed DB and RabbitMQ connections are `ok`, and historical isolated RabbitMQ/PostgreSQL evidence exists, but the current live API submission cannot reach RabbitMQ because MS1 enrollment verification fails first. Historical `MS6_RABBITMQ_INTEGRATION_VALIDATION_REPORT.md` results are kept as historical evidence, not current E2E proof.
4. **Existing default container not replaced:** `unilearn-ms6-ai-1` still runs the old image on port 8086. The new code was validated in a separate container/image. For a live demo through the Gateway with Swagger at `/api/ai/v1/docs`, use the newly built image or rebuild/recreate MS6 separately under explicit approval.
5. **Official requirements unavailable:** Blackboard and the original professor email were not accessed; exact professor scenarios, deadlines and rubric remain unknown. The demo guide is implementation-driven and provisional.
6. **Repository state:** MS6 test/doc changes remain uncommitted locally as requested; HEAD remains `f0c353a` on `sync/unify-main`.

## 6. Historical evidence versus current pass

Earlier reports (`MS6_RABBITMQ_INTEGRATION_VALIDATION_REPORT.md`, `MS6_FINAL_MISSION_ADDENDUM_2026-12-31.md`, `HOMEWORK_SYNC_ASYNC_REPORT.md`) contain historical counts and earlier “NOT VERIFIED” statements from prior snapshots. They are retained as history. In particular, the earlier addendum’s `94 passed` figure was not the baseline observed on this checkout in this pass: the verified baseline was `11 failed, 83 passed`, and the final verified result after test fixes is `94 passed, 0 failed, 0 skipped in 2.01s`. Current live observations are only those in sections 3–4 above.
