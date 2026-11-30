# Course Selection System (线上选课系统)

English overview — the full documentation is in the [Chinese README](README.md).

A full-stack course selection system for universities. Students register themselves and enroll in / drop courses per semester, view their timetable and grades; teachers manage their own courses, rosters and grade entry; administrators maintain courses, prerequisites, grades, accounts, enrollment windows and the semester dictionary, backed by dashboards and CSV/Excel import-export.

Courses are **term-scoped**: the same course can be re-offered every semester as an independent section, and enrollment, timetables, credits and dashboards are all filtered by term. Every request carries a **traceId**, so a production error can be pinpointed in the logs by one ID.

## Highlights

- **No overselling under concurrency** — seat decrement is a conditional atomic `UPDATE ... WHERE selected_count < capacity`; time-conflict detection serializes on a `SELECT ... FOR UPDATE` row lock per student, backed by a unique index in the database.
- **Retake-aware grading** — students may retake a failed course in a later term; the attempt is recorded (`enrollment.retake`), credits and weighted averages are deduplicated by course code (highest attempt wins), and whether retaking a *passed* course is allowed is a config switch.
- **Prerequisite checking by grade history** — a `LEFT JOIN + MAX(score)` query returns every unmet prerequisite in one shot (distinguishing "not taken" from "best score 55"), with a DFS cycle check when admins edit prerequisite graphs.
- **Semester dictionary** — switch the current term in the admin UI; selection, timetable, credits and dashboards follow immediately, no restart. `TermClock` caches the value in-process because every request reads it.
- **Grade import** — CSV and Excel share one row-by-row validator (upsert by student + course + term); failures return physical row numbers without rolling back the batch; format is detected by extension *and* file header, encoding auto-detected (UTF-8 / GBK / BOM).
- **Audit log with retention** — every critical write is recorded with an operator-name snapshot and an independent `REQUIRES_NEW` transaction; expired rows are purged in batches on schedule.
- **Observability** — 16-char traceId per request (MDC + response header + error body); inbound `X-Request-Id` with control characters is regenerated to prevent log injection.

## Stack

| Layer | Choice |
| --- | --- |
| Backend | Spring Boot 3.3.5, MyBatis-Plus 3.5.7, JWT (jjwt), BCrypt, MySQL 8, springdoc-openapi, Apache POI |
| Frontend | Vue 3, Vite 6, Pinia, Vue Router 4, Element Plus (on-demand import + lazy routes) |
| Tests | JUnit integration tests against a real MySQL (21 classes / 75 cases), Vitest + jsdom (22 cases) |
| CI | GitHub Actions: MySQL 8 service container + `mvn test`, parallel frontend lint / test / build |
| Deploy | Docker Compose, or bare-metal systemd + Nginx (build / install / rollback scripts included) |

## Quick Start

```bash
docker compose up --build
# open http://localhost:8080
```

Or local development (JDK 17+, Node 20+, MySQL 8.0.16+):

```bash
cd database && mysql -uroot -p < schema.sql && mysql -uroot -p < seed.sql
cd backend  && DB_PASSWORD=... JWT_SECRET=<32+ random bytes> mvn spring-boot:run
cd frontend && npm install && npm run dev   # http://localhost:5173
```

Demo accounts (local only): `student1` / `teacher1` / `admin`, password `123456`. Swagger UI at `/api/swagger-ui.html`.

See the [Chinese README](README.md) for the full API table (48 endpoints), configuration reference (22 environment variables), design notes and known limitations.

## License

[MIT](LICENSE)
