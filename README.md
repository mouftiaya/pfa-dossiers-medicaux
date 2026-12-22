# Diabetes clinic – starter (Spring microservices + Angular)

First working slice: **login → patient list**, going through the whole chain.

```
Angular (4200) ──> API Gateway (8080) ──> auth-service    (8081) ──> auth database
                        │                  patient-service (8082) ──> patient database
                        └── Eureka (8761): services register here and are found by name
```

| Folder | What it is | Port |
|---|---|---|
| `backend/eureka-server` | Service registry | 8761 |
| `backend/api-gateway` | Single entry point, routes `/api/auth/**` and `/api/patients/**`, CORS for Angular | 8080 |
| `backend/auth-service` | Login, issues a JWT (HS256) with the user's role | 8081 |
| `backend/patient-service` | Patient CRUD, checks the JWT and the role | 8082 |
| `backend/consultation-service` | Visit history per patient (date, reason, notes, prescribed analyses, diagnosis) | 8083 |
| `backend/results-service` | Lab results: upload + extraction, review by the doctor, flags (normal / low / high / critical / invalid); medical staff only | 8084 |
| `backend/ai-service` | Rule-based interpretation of validated results (doctor only) | 8085 |
| `backend/glucose-monitoring-service` | **(v2)** Glucose measurements entered by the patient, targets set by the doctor, statistics | 8086 |
| `backend/notification-service` | **(v2)** Alert detection, alert follow-up by the assistant, non-medical messages to the patient | 8087 |
| `frontend` | Angular 19 app (login, patient list/search/create, patient page with visit history; edit/delete of a patient file: assistant only) | 4200 |
| `docker-compose.yml` | Optional PostgreSQL with one database per service | 5432 |

## Prerequisites
JDK 17 or 21, Maven (or IntelliJ's bundled one), Node.js LTS (18.19+, 20.11+ or 22+). Docker is optional (only for PostgreSQL).

## Run it

**1. Database**
Nothing to install: by default each service uses an embedded H2 database, stored in a `data/` folder next to where you start the service. To reset the data, stop the service and delete that folder.

**MySQL / phpMyAdmin (XAMPP, WAMP, MySQL Server)**
1. Start MySQL (XAMPP: *Start* next to MySQL), open phpMyAdmin (`http://localhost/phpmyadmin`), tab **SQL**, paste the content of `database/mysql/create-databases.sql` and run it. It creates the 7 databases (`authdb`, `patientdb`, `consultationdb`, `resultsdb`, `aidb`, `glucosedb`, `notificationdb`) in utf8mb4. You do not create tables: the services create them at their first start.
2. Start with `.\start-all.ps1 -WithFrontend -Mysql` (or double-click `start-all-mysql.bat`). From IntelliJ / a terminal, set `SPRING_PROFILES_ACTIVE=mysql` instead.
3. Default login is `root` with an empty password (XAMPP). Otherwise set `MYSQL_USER`, `MYSQL_PASSWORD` (and `MYSQL_HOST`, `MYSQL_PORT` if not `localhost:3306`).
After the first start, refresh phpMyAdmin: the tables and the seeded data (demo accounts, analysis catalogue, reference intervals) are there. Data kept in the H2 `data/` folders is not copied to MySQL. XAMPP ships MariaDB, which works with the same driver; if you use an older MariaDB and see a dialect error, tell me the message.

*Optional, later:* to use PostgreSQL instead (via `docker compose up -d`, or a local install with databases `authdb` and `patientdb`), set the environment variables `DB_URL`, `DB_USER` and `DB_PASSWORD` before starting the services, e.g. `DB_URL=jdbc:postgresql://localhost:5432/authdb` for auth-service.

**2. Backend** – start in this order, wait for each to finish starting.
In IntelliJ: open `backend/pom.xml` as a project, then Run each `*Application` class.
Or from a terminal, in four terminals:
```
cd backend/eureka-server   && mvn spring-boot:run
cd backend/auth-service    && mvn spring-boot:run
cd backend/patient-service && mvn spring-boot:run
cd backend/consultation-service && mvn spring-boot:run
cd backend/api-gateway     && mvn spring-boot:run
```
Check http://localhost:8761: `AUTH-SERVICE`, `PATIENT-SERVICE`, `CONSULTATION-SERVICE` and `API-GATEWAY` must be listed.
If you add the new module in IntelliJ and it is not recognised, reload the Maven project (Maven tab > reload icon).

**3. Frontend**
```
cd frontend
npm install
npm start
```
Open http://localhost:4200.

## Demo accounts (created on first start, DEV ONLY)
| Username | Password | Role | Can |
|---|---|---|---|
| `doctor` | `doctor123` | DOCTOR | read and create patients (cannot edit or delete a file); record and delete consultations; validate lab results |
| `assistant` | `assistant123` | ASSISTANT | read, create, **edit and delete** patients; read consultations (cannot record them) |
| `admin` | `admin123` | ADMIN | no access to patient data (reserved for user management later) |

Three fictional patients are also created on first start.

## Quick test without the frontend
```
curl -X POST http://localhost:8080/api/auth/login -H "Content-Type: application/json" -d '{"username":"doctor","password":"doctor123"}'
curl http://localhost:8080/api/patients -H "Authorization: Bearer <token from above>"
```

## Things to know
- `ddl-auto: update` creates the tables for you: fine for a PFA in development, not for production.
- The JWT secret has a default value in both services' `application.yml`. Set the `JWT_SECRET` environment variable (same value for both) outside development.
- Port already in use? Change `server.port` in the service's `application.yml` (and the gateway route / `frontend/src/app/config.ts` if it is the gateway).
- Adding the next service (consultation, lab results, AI): copy `patient-service`, change name, port, database and package, add a route in the gateway's `application.yml`, add the database name in `docker/init-db.sql` (for an existing volume: `docker compose down -v` first, or create it manually).

## Version 2 (new cahier des charges)

What was added on top of the first version:

- **Patient portal** (role `PATIENT`): own glucose measurements (mg/dL) only, with the last measurement (low / in target / high), a colour bar and a curve, and day / week / month statistics against the doctor's targets. The patient does **not** see lab results (they are for the medical staff).
- **Patient accounts**: the *assistant* creates the account from the patient file and gives the patient a one-time activation link (valid 72 h; `/activate?token=...`). The patient chooses his password. The administrator cannot create patient accounts.
- **Glucose Monitoring Service** and **Notification Service** (see the table above). Alerts: high / low / critical glucose, unusual variation, persistent high or low values, no measurement for N days, critical lab value. The assistant follows the alerts up (contacted, follow-up organised, consultation proposed, note, resolved). The doctor sees alert type / severity / status but **not the individual values**; the doctor's glucose view is limited to a summary.
- **Patient notifications** (e-mail / SMS): the text never contains medical information. By default messages are only written to the log (`LoggingEmailSender`, `LoggingSmsSender`); set `notifications.email.enabled=true` and the `spring.mail.*` properties for real e-mails, and plug an SMS provider in `SmsSender`.
- **Results**: new flags `CRITICAL_LOW`, `CRITICAL_HIGH` and `INVALID` (impossible value: the result cannot be validated until corrected), cardiology parameters (HDL, potassium, sodium, urea, troponin, NT-proBNP), and an alert to the assistant when a validated result contains a critical value.
- **External Config Server**: every service (except Eureka) can read its configuration from a Config Server on `CONFIG_SERVER_URL` (default `http://localhost:8888`); it is optional, the services start without it. See `docs/config-server.md`.

### Start everything at once (Windows)
Double-click `start-all.bat` (backend + Angular app) and `stop-all.bat` to stop it all, or from PowerShell: `.\start-all.ps1 -WithFrontend`. The script starts each service in its own window, in the right order, and waits for each port before starting the next one. Needs Maven (`mvn`) in the PATH; the first start takes a few minutes.

### Start order
`eureka-server`, (Config Server, if you use it), `auth-service`, `patient-service`, `consultation-service`, `results-service`, `ai-service`, `glucose-monitoring-service`, `notification-service`, `api-gateway`, then the frontend.

### Upgrading an existing database (IMPORTANT)
Hibernate creates a check constraint for enum columns and `ddl-auto: update` does not change it, so with an H2 / PostgreSQL database created by the first version:
- **auth-service**: the new role `PATIENT` is refused by the old constraint;
- **results-service**: the new flags are refused.
In development, stop the services and delete the `data/` folder of `auth-service` and `results-service` (demo accounts and catalogue are recreated). With PostgreSQL, drop and recreate `authdb` and `resultsdb`, or alter the constraint. The new columns of the patient file (e-mail) are added automatically.

### Alerts based on the trend, not on one measurement
A single glucose value (too high or too low) never raises an alert. The ai-service reads, for each patient, the
aggregated history of the last 6 weeks from glucose-monitoring-service (every night at 02:00, or with the button
"Lancer l'analyse IA" on the Alertes page) and only reports a **persistent** problem: enough data (28 days with
measurements, 4 judged weeks) and glucose above the target (or below the low threshold) for at least 75 % of the weeks.
The notification-service then creates one alert marked "IA x/100" for the assistant (no message is sent to the patient
by itself). On the alert page the assistant can call the patient or edit and send the suggested e-mail
(`GET /api/alerts/{id}/email-draft`, `POST /api/alerts/{id}/send-email`). Thresholds are in `ai-service/.../application.yml`
(`ai.glucose-risk.*`). The analysis is rule based (not a trained model): it is an indicator, the doctor decides.

To try it without waiting weeks: log in as a patient, then `POST /api/glucose/me/demo-history?profile=HIGH&days=60`
(profiles STABLE, HIGH, LOW; replaces the last days of that patient with generated values; disable it with
`GLUCOSE_DEMO_ENABLED=false`), then click "Lancer l'analyse IA" as the assistant. The old behaviour (instant alerts)
can be switched back on with `INSTANT_GLUCOSE_ALERTS=true` on the notification-service. Databases are unchanged
(embedded H2); no new table, only a nullable column `ai_score` in `alerts` (added automatically).

### Results dashboard and CSV import
- **Doctor:** the patient page has a link "Tableau de bord des analyses" (route `/patients/:id/dashboard`): latest value of each parameter with its reference range, trend and small curve, results waiting for validation, history of the lab reports.
- **Patient:** on "Ma glycémie", the button "Importer un fichier" adds measurements from a CSV file (`POST /api/glucose/me/import`): date, time, value (mg/dL or mmol/L), optional moment and note; separators `;` `,` or tab; duplicates are skipped and unreadable lines reported. A template file can be downloaded from the page.
- Typed lab values outside the plausible range of the parameter (for example 1000 g/L of glucose) are refused by the forms and by the API.

### Lab results: reference range, therapeutic target, critical and technical limits (kept separate)
A lab value is no longer judged against one healthy-population interval. Four different notions are stored and shown apart
(results-service, package `interpretation`; the logic is pure Java and unit-tested):

| Notion | Meaning | Where it is stored |
|---|---|---|
| Biological reference interval | the laboratory's interval for a reference population (sex, age) | the interval **printed on the report** when it could be read (`lab_values.lab_ref_*`), else `reference_intervals` (with source and version) |
| Therapeutic target | what is acceptable **for this patient** with diabetes | `patient_targets` (set by the diabetologist, always wins), else `clinical_targets` (published guideline), else none |
| Critical thresholds | values that need urgent attention (a medical alert, not an error) | patient target, else guideline rule, else `analysis_parameters.critical_*` |
| Technical limits | physiologically impossible values (typing / OCR error) | `analysis_parameters.valid_min / valid_max` |

Sequence for each value: (1) technical check (number, supported unit, possible value) -> (2) comparison with the reference interval ->
(3) comparison with the target in force on the result date -> (4) critical thresholds -> (5) final status among
`WITHIN_REFERENCE_RANGE`, `OUTSIDE_REFERENCE_RANGE`, `WITHIN_CLINICAL_TARGET`, `OUTSIDE_CLINICAL_TARGET`, `CRITICAL_VALUE`,
`REQUIRES_VERIFICATION`, `INVALID_FORMAT`, `UNIT_MISMATCH`, `NO_APPLICABLE_TARGET` (same names in the Angular app). A fasting glucose of
1.15 g/L is *outside the healthy reference* but *inside the adult target 0.80-1.30 g/L*: it is never called invalid. 4.5 g/L is a possible value: it
is a critical value to verify, not a typing error. Only a technical problem (impossible value, unknown unit) blocks the validation by the doctor.

Rules that avoid medical errors:
- **No diabetes target is invented.** Seeded guideline targets exist only for glycemia and HbA1c. Creatinine, lipids, electrolytes,
  cardiac markers (and any new parameter such as haemoglobin or vitamin B12) are compared with their reference interval only;
  the diabetes type never widens an interval.
- A rule applies only if **every condition it states is known**: unknown birth date, sex, diabetes type or pregnancy never matches a
  rule that needs it (the screen says which information is missing). For HbA1c the general target is not applied from 65 years: the doctor sets it.
- The most specific rule wins (exact diabetes type > any diabetes type); an individual target (min / max / critical, with a clinical
  justification, versioned, history kept) beats every general rule. Only the DOCTOR can set or remove it (`PUT/DELETE /api/results/patients/{id}/targets/{code}`).
- OCR: unit and printed interval are read next to the value, converted with exact factors (mg/dL, mmol/L, µmol/L, mmol/mol...), kept as
  printed, and anything unclear (no unit, unreadable interval) sets `REQUIRES_VERIFICATION`. A document never changes a target. The assistant corrects the value before validation.
- Every seeded interval carries its **source and version** and `clinicianReviewed = false` ("à valider par le médecin" on screen).

New API: `GET /api/results/reference-data`, `GET /api/results/patients/{id}/targets`, `.../targets/{code}/history`; results and evolution points now carry an
`interpretation` object (the old `flag` field is kept for the graphs and the AI service). Patient file: new nullable field `pregnant` (women only).
Screens: result detail (laboratory reference / therapeutic target / classification columns), "Objectifs thérapeutiques" page (`/patients/:id/targets`), dashboard, evolution.

**Database:** only additive changes, applied automatically by `ddl-auto: update` (no data is deleted): new tables `reference_intervals`, `clinical_targets`,
`patient_targets`, `parameter_units`; new nullable columns `lab_values.entered_value / entered_unit / lab_ref_min / lab_ref_max / lab_ref_text / extracted / extraction_notes`,
`analysis_parameters.limits_source`, `patients.pregnant`. The seeding is idempotent and never overwrites a row. Old results keep working (no stored interpretation: it is recomputed at each read).

### Doctor dashboards: laboratory results and glycemia (two panels, each can be hidden)
`/patients/:id/dashboard` now shows two panels, each with a "Masquer / Afficher" button (the choice is remembered in the browser):
- **Analyses de laboratoire:** one card per parameter with a gauge (green zone = therapeutic target, or the laboratory reference when the parameter has no target; marker = the value; yellow = to examine, red = critical), a search box and an "À examiner" filter.
- **Suivi glycémique:** for each month (or fortnight, or week: buttons "Par mois / Par quinzaine / Par semaine") the **share of measurements below the target (orange), in the target (green) and above the target (red)**, with the target of the patient set by the doctor. `GET /api/glucose/patients/{id}/range-report?period=MONTH|FORTNIGHT|WEEK&count=6` (DOCTOR only).
  **No glucose value, average, minimum or maximum is returned or shown** (rule of the cahier des charges, checked by a unit test). A period with fewer than 5 measurements shows "Données insuffisantes" instead of a percentage (percentages of 2 readings would reveal them). Severe episodes are only flagged ("Hypoglycémie sévère", "Hyperglycémie sévère"), without the value. Percentages are whole numbers that always add up to 100.
The patient still sees his own exact values on "Ma glycémie". The old numeric summary (average, counts) is no longer shown to the doctor.
The look was changed to an indigo / lavender theme (sidebar, rounded white cards).

### Variables to set outside development
`JWT_SECRET` (same value everywhere), `INTERNAL_API_KEY` (same value in auth, patient, results, glucose and notification services; protects the `/internal/**` endpoints, which the gateway never exposes), `FRONTEND_URL` (auth-service, used to build the activation links), `EUREKA_URL`, `CONFIG_SERVER_URL`.

### Medical values to confirm
The reference intervals, guideline targets, valid ranges and critical limits (results-service `DataInitializer`, each with its source; all flagged `clinicianReviewed = false`), the glucose defaults (glucose-monitoring-service, mg/dL) and the AI thresholds are common adult values used as a starting point. The doctor of the cabinet must confirm them before any real use.

## Version 8
Backend completion (consultation statuses and search, paged patients, read/unread alerts, structured AI suggestions, extended audit). See `docs/V8-CHANGES.md` for every change, the files, the endpoints and the exact test status.
