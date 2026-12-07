# Leave Management API

Spring Boot 3.3 (Java 17), MySQL, JWT. Hierarchical leave approval: Employee, Manager, HR, General Manager.

## Run

1. Start MySQL. The database `leave_db` is created automatically.
2. Set environment variables (PowerShell):

```powershell
$env:DB_PASSWORD = "your-mysql-password"
$env:JWT_SECRET = "a-long-random-string-of-at-least-32-characters"
$env:BOOTSTRAP_GM_EMAIL = "gm@yourcompany.com"
$env:BOOTSTRAP_GM_PASSWORD = "choose-a-strong-password"
$env:BOOTSTRAP_GM_JOIN_DATE = "2020-01-01"
```

3. Start the app:

```powershell
mvn spring-boot:run
```

Swagger UI: http://localhost:8080/swagger-ui.html

The General Manager is created only when the `employee` table is empty. Log in at `POST /api/auth/login`, then create the HR, managers and employees with `POST /api/employees`.

## Endpoints

| Endpoint | Who | Purpose |
|---|---|---|
| `POST /api/auth/login` | public | get a JWT |
| `GET /api/employees/me` | any | own profile |
| `GET /api/employees`, `POST /api/employees`, `PUT /api/employees/{id}/reporting-manager` | HR, GM | manage employees (only the GM may create HR or GM) |
| `POST /api/leaves` | any | apply (the system picks the leave type) |
| `GET /api/leaves/my` | any | own requests |
| `GET /api/leaves/pending-approvals` | any | requests I may decide |
| `PUT /api/leaves/{id}/approve`, `/reject` (body `{"reason": "..."}`), `/cancel` | approver / owner | decide or cancel |
| `GET /api/balances/my?date=yyyy-MM-dd` | any | balance for the period containing the date |

## Rules in code

- Routing: `service/approval/ApproverResolver.java`
- Periods, entitlements, pro-rating: `service/LeavePolicy.java`
- Leave type choice, balances: `service/LeaveBalanceService.java`
- Balances are computed on demand; pending requests reserve balance.

## Tests

```powershell
mvn test
```

Unit tests cover the leave policy and the routing. One integration test walks the whole hierarchy against H2 in MySQL mode.
