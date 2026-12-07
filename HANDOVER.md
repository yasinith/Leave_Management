# Handover: Leave Management System (for Claude Code)

You are continuing a project that was designed and built in a previous Claude session. This file holds everything you need: the requirements, the decisions already made, what exists, what is verified, and what to do next. Do not re-ask the user about decisions listed here.

## 1. What the project is

A company leave approval system with a strict hierarchy: Employee, Reporting Manager, HR Manager, General Manager (GM).

**Tech stack (decided by the user):** Spring Boot (Java 17), React (frontend, not started), MySQL. Simple REST API with DTOs between frontend and backend.

**Explicitly deferred (user said: leave out for now, add only if needed):** microservices, Kafka or other messaging, caching layers, public holiday table, email notifications.

## 2. Business rules (all confirmed by the user)

### Approval routing (single step)

| Applicant | Approver | If approver is on approved leave |
|---|---|---|
| Employee with a reporting manager | The reporting manager | Escalates to HR (any HR person) |
| Employee without a reporting manager | HR (any HR person) | n/a |
| Reporting Manager | HR (any HR person) | n/a |
| HR Manager | General Manager (always available) | n/a |
| General Manager | No approval, the leave is only recorded as APPROVED | n/a |

- "Unavailable" means the approver has an APPROVED leave overlapping the requested dates (no manual flag).
- Escalation goes only up to HR, because there are several HR people.
- Rejection requires a reason, and the reason is saved with the rejected leave.
- Anyone can request a half-day leave.
- A person cannot decide their own request.

### Leave entitlements

- **Established employees:** annual 14, casual 7, medical 7 per year.
- Annual and casual leave are used first. Medical leave only when both are exhausted.
- The system picks the leave type. The employee may only ask for medical (`useMedical: true`), and it is allowed only when annual and casual remaining are both 0.
- Pending requests reserve balance.
- Unused leave expires at the end of the leave year (no carry-forward).
- Weekends are not counted as leave days. Public holidays are not handled (deferred).

### New joiners

- **First year (from join date, personal year until the first anniversary):**
  - No annual leave.
  - No separate medical leave. It is folded into the casual pool.
  - Casual pool accrues 1 day per 2 completed months, plus a half day after the first completed month (not additive: month 1 gives 0.5, month 2 gives 1).
  - Example: 5 days at 11 months, 6 would be reached at 12 months, but that is the anniversary.
- **Transition year (first anniversary until 31 Dec of that year):** pro-rated 14/7/7 by the completed months left in the calendar year (months between the anniversary and the next 1 Jan, floored), rounded to the nearest half day.
- **Every later year:** calendar year (1 Jan to 31 Dec), full 14/7/7.

### General Manager

- GM leave is auto-approved with no approver, and it is never refused for lack of balance (user confirmed "skip check").
- The system still picks a leave type for the record: annual if it covers the days, else casual, else medical if requested, else annual (balance may go negative).
- Date checks, overlap check and the single-period rule still apply to the GM.

## 3. Design decisions already made

- Balances are **computed on demand**, never stored. `remaining = allocation for period - sum(days of PENDING and APPROVED requests starting in the period)`. No scheduler or balance column.
- Entitlements are computed from `join_date` in code (`LeavePolicy`), so there is no entitlement table.
- A request cannot span two leave periods (for example across the first anniversary or 31 Dec). The user has to split it. The error message says how.
- Manual mapper (`LeaveMapper`) instead of MapStruct.
- Stateless JWT. The auth filter reloads the employee from the database on every request, so role and active changes apply immediately.
- Approver assignment: `approver_id` is set only for a specific person (the reporting manager). Otherwise `approver_role` (HR or GM) is a pool and anyone with that role can decide.
- Concurrency: pessimistic row lock on the employee while applying (prevents over-spending), and `@Version` on `leave_request` for decisions.
- Creating HR or GM accounts requires the GM. HR can create employees and managers. A reporting manager must be an active user with role MANAGER, and only role EMPLOYEE can have one.

## 4. Current state

### Verified

`mvn test` passes with 19 tests: unit tests for `LeavePolicy`, `ApproverResolver`, `LeaveBalanceService`, plus one end-to-end integration test (`LeaveFlowIntegrationTest`) that walks the full hierarchy using MockMvc, real security, real Flyway migration and H2 in MySQL mode.

### Not verified

- **Never run against a real MySQL.** Things to watch on first run: Hibernate `ddl-auto=validate` against MySQL column types (enum columns are mapped with `@JdbcTypeCode(SqlTypes.VARCHAR)` to avoid an ENUM-type mismatch), and pessimistic locking behavior.
- The app has never been started with `spring-boot:run` against MySQL, and Swagger was not opened.
- No frontend exists.

### Project layout

```
pom.xml                          Spring Boot 3.3.5, Java 17, jjwt 0.12.6, springdoc 2.6.0
src/main/resources/
  application.properties         env-driven config (DB_URL, DB_USERNAME, DB_PASSWORD, JWT_SECRET, ...)
  db/migration/V1__init.sql      employee, leave_request tables + indexes
src/main/java/com/company/leavemanagement/
  controller/   AuthController, EmployeeController, LeaveController, BalanceController
  service/      LeavePolicy (pure rules), LeaveBalanceService, LeaveRequestService,
                EmployeeService, AuthService
  service/approval/ApproverResolver.java
  repository/   EmployeeRepository, LeaveRequestRepository
  entity/       Employee, LeaveRequest, Role, LeaveType, LeaveStatus
  dto/request/, dto/response/    records (PageResponse, ErrorResponse included)
  mapper/       LeaveMapper
  security/     JwtService, JwtAuthFilter, EmployeeUserDetailsService, AuthenticatedUser
  config/       SecurityConfig, BootstrapRunner
  exception/    BusinessRule/NotFound/ForbiddenOperation/Conflict + GlobalExceptionHandler
src/test/...    LeavePolicyTest, ApproverResolverTest, LeaveBalanceServiceTest, LeaveFlowIntegrationTest
```

### API

| Endpoint | Who | Purpose |
|---|---|---|
| `POST /api/auth/login` | public | returns `{token, tokenType, employee}` |
| `GET /api/employees/me` | any | own profile |
| `GET /api/employees` | HR, GM | paged list |
| `POST /api/employees` | HR, GM | create (HR or GM roles only by GM) |
| `PUT /api/employees/{id}/reporting-manager` | HR, GM | body `{reportingManagerId}` (null removes) |
| `POST /api/leaves` | any | body `{startDate, endDate, halfDay, reason, useMedical}` |
| `GET /api/leaves/my` | any | paged |
| `GET /api/leaves/pending-approvals` | any | requests assigned to me or my role pool |
| `PUT /api/leaves/{id}/approve` | assigned approver | |
| `PUT /api/leaves/{id}/reject` | assigned approver | body `{reason}` (required) |
| `PUT /api/leaves/{id}/cancel` | owner | only while PENDING |
| `GET /api/balances/my?date=yyyy-MM-dd` | any | balance of the period containing the date |

Errors use `ErrorResponse {timestamp, status, error, message, details[]}`: 400 rule/validation, 401 bad login or token, 403 not allowed, 404, 409 conflict.

## 5. How to run

Windows notes: `mvn` was not on PATH in the previous environment. Maven 3.9.9 exists at `C:\Users\Acer\.m2\wrapper\dists\apache-maven-3.9.9-bin\4nf9hui3q3djbarqar9g711ggc\apache-maven-3.9.9\bin\mvn.cmd` and JDK 17 at `C:\Program Files\Java\jdk-17.0.2`. MySQL 8.0 is installed locally.

```powershell
$env:DB_PASSWORD = "<mysql password>"
$env:JWT_SECRET = "<at least 32 characters>"
$env:BOOTSTRAP_GM_EMAIL = "gm@yourcompany.com"
$env:BOOTSTRAP_GM_PASSWORD = "<8+ characters>"
$env:BOOTSTRAP_GM_JOIN_DATE = "2020-01-01"
mvn spring-boot:run
```

The database `leave_db` is created automatically (`createDatabaseIfNotExist=true`). The first GM is created only when the employee table is empty. Swagger UI: `http://localhost:8080/swagger-ui.html`.

## 6. Suggested next steps

1. Run the app against the real MySQL and fix anything Hibernate validation or Flyway reports. Smoke-test through Swagger: log in as the GM, create an HR, a manager and two employees, apply, approve, reject.
2. Build the React frontend (not started): login, my leaves, apply form with half-day option, balance view, pending approvals with approve/reject (reason required), employee admin for HR and GM. Suggested: Vite, React Router with role-based protected routes, TanStack Query, React Hook Form. CORS already allows `http://localhost:5173` and `http://localhost:3000` (`CORS_ORIGINS` to change).
3. Optional later: deactivate-employee endpoint, an endpoint listing all leaves for HR or GM, public holidays, email notifications, Testcontainers MySQL tests, Docker Compose for MySQL.

## 7. Known limits and things to watch

- Routing is decided at submission time. If a reporting manager goes on leave after an employee has applied, the request stays with the manager.
- Pending requests count against balance, and a cancelled or rejected request releases it automatically (it is derived).
- The first-year accrual is evaluated at the leave's start date.
- The default `app.jwt.secret` in `application.properties` is for development only. Always set `JWT_SECRET` outside local development.
- Do not commit real passwords. All secrets come from environment variables.
- Tests print a lot of MockMvc output. To see only results, redirect to a file and filter on `Tests run:` and `BUILD`.
