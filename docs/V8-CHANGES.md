# Version 8 — backend completion

Base: version 7 (nothing of v5, v6, v7 is removed). Data: **no table or row is dropped, renamed or reset**.
Existing H2 files, MySQL and PostgreSQL databases keep working; `ddl-auto` stays `update`.

## 1. Database changes (all additive, nullable)

| Database | Table | New columns | Why |
|---|---|---|---|
| consultationdb | `consultations` | status, appointment_time, symptoms, observations, treatment, recommendations, follow_up, follow_up_date, completed_by, completed_at, updated_at | consultation life cycle, scheduling, clinical fields |
| patientdb | `patients` | medical_conditions, emergency_contact_name / _phone / _relation | conditions other than diabetes, emergency contact |
| notificationdb | `alerts` | read_at, read_by | read / unread |
| authdb | `audit_logs` | resource, outcome | audit: actor, action, resource, outcome, time |
| aidb | `ai_suggestions` | structured_json | structured suggestion |

Existing consultations have an empty `status`: the code reads them as COMPLETED and fills the column at startup
(`StatusBackfill`, only where it is empty). `database/migrations/v8-additive-columns.sql` lists the same changes for a
database managed by hand. No enum value was added to an existing enum column (Hibernate would not update its check constraint).

## 2. Service by service

### consultation-service
- Statuses `SCHEDULED → IN_PROGRESS → COMPLETED`, or `CANCELLED` (`ConsultationWorkflow`, pure rules). COMPLETED / CANCELLED are final.
- A SCHEDULED consultation may be today or later; any other status cannot be in the future (the former `@PastOrPresent` is now this rule).
- A consultation created without a status (the existing Angular form) is COMPLETED, exactly as before.
- Only the DOCTOR creates, edits, changes status or deletes (unchanged rule); the assistant reads.
- Responses are DTOs (`ConsultationResponse`) with the same field names as before plus the new ones.
- **New endpoints**: `GET /api/consultations/search?patientId&doctor&status&from&to&q&page&size` (paged),
  `GET /api/consultations/mine?status&page&size`, `PATCH /api/consultations/{id}/status` body `{"status":"IN_PROGRESS"}` (409 if the move is not allowed).
- Unchanged URLs: `GET /api/consultations?patientId=`, `GET|PUT|DELETE /{id}`, `POST`, `PUT /{id}/diagnosis`.
- Note: `PUT /{id}` replaces the optional new fields with what is sent; the old form does not send them.

### patient-service
- New fields: medical conditions, emergency contact (name, phone, relation).
- Responses are DTOs (`PatientResponse`), same names plus the new fields.
- **New endpoint**: `GET /api/patients/page?q&diabetesType&page&size` (paged, every word of `q` must match first or last name).
  `GET /api/patients?search=` is unchanged.
- Create / update / delete are audited.

### notification-service
- Alerts have a shared read / unread marker. **New**: `PATCH /api/alerts/{id}/read`, `PATCH /api/alerts/{id}/unread`,
  `POST /api/alerts/read-all`, `GET /api/alerts?unread=true|false`; the summary has an `unread` counter; alert DTOs have `readAt`, `readBy`.
- Doctors and assistants can mark; deleting and acting stay assistant-only; a doctor still never receives the alert detail text.
- Already present and kept: history of actions, history of messages to patients (`DeliveryStatus`), de-duplication of open alerts.
- E-mail is really sent only if SMTP is configured; SMS is still the logging implementation (not sent).

### results-service
- Result creation, upload, correction request, validation (success **and** failure) and deletion are audited.
- Statuses are unchanged (patient-aware model of v5): see section 5.

### ai-service
- A suggestion is now structured: summary, findings, abnormal values, possible clinical significance (cautious wording),
  trends against earlier validated results, questions for the doctor, follow-up topics, warnings, limitations, missing information.
- It relies on the interpretation of results-service (reference interval, therapeutic target, critical limits kept apart), so
  a glucose of 1.20 g/L is reported as outside the reference but inside the target of a patient with diabetes, and creatinine
  is judged on its own reference interval. The old hard-coded diabetes thresholds are gone.
- Context: earlier validated results and the aggregated glucose follow-up (percentages of evaluable weeks only, never a value).
  If a service does not answer, the suggestion says what is missing.
- Safety: never diagnoses, prescribes or changes a treatment; nothing is written to the medical record until the doctor decides
  (APPROVED / MODIFIED writes the doctor's kept text into the consultation, REJECTED writes nothing).
- Response `AnalysisResponse` has a new `structured` object; `suggestedDiagnosis` keeps a readable text rendering for the existing screens.
- Analysis and decision are audited.

### auth-service
- `POST /internal/audit` (header `X-Internal-Key`, never routed by the gateway): audit lines from the other services.
- Audit lines now have `resource` and `outcome`. The admin page keeps working; it does not show the two columns yet.

### api-gateway
- CORS now allows `PATCH` (needed by the new status and read endpoints).

### Audit coverage
Actor, action, resource, outcome, time. Audited: accounts (already), patient create / update / delete, consultation create / update /
status / delete / diagnosis, result create / upload / correction / validation / delete, AI analysis and decision, alert action / delete / e-mail.
No medical value is written to the journal. An audit failure never blocks the operation (best effort, logged).

## 3. Files

Added: `database/migrations/v8-additive-columns.sql`, `docs/V8-CHANGES.md`; consultation-service: `ConsultationStatus`, `ConsultationResponse`,
`StatusRequest`, `ConsultationWorkflow`, `ConsultationSearch`, `StatusBackfill`, `RestClientConfig`, `AuditClient`; patient-service: `PatientResponse`,
`PatientSearch`, `RestClientConfig`, `AuditClient`; notification-service: `AuditClient`; results-service: `AuditClient`; ai-service: `SuggestionBuilder`,
`AuditClient`; auth-service: `InternalAuditController`. Tests: see section 4.
Modified: see `git diff` / the patch (poms of consultation, patient, auth: `spring-boot-starter-test`; gateway `application.yml`).
Removed: nothing (the old rule-by-rule text of `DiagnosisEngine` was replaced by `SuggestionBuilder`).

## 4. Tests — what was actually run

Maven Central is not reachable from the environment where this version was written, so **`mvn test` was NOT run**.
What was run: the sources of the modified classes were compiled with `javac`, and 31 unit tests of the pure logic were executed
with a minimal JUnit stand-in (all passed): ConsultationWorkflowTest, SuggestionBuilderTest (11), AuditLogTest, PatientResponseTest, AlertReadStateTest.
Classes that need Spring (controllers, repositories, security, clients) were not run: they were only read and syntax-checked.
**Run `mvn test` in each service on your PC before using this version** and tell me about any failure.

## 5. Choices that differ from the original request
- Statuses stay those of v5 (WITHIN_REFERENCE_RANGE, OUTSIDE_CLINICAL_TARGET, CRITICAL_VALUE...) instead of NORMAL / LOW / HIGH / CRITICAL, and AI statuses stay APPROVED / MODIFIED / REJECTED instead of ACCEPTED (your choice).
- Not done: notification types for consultations and account events (adding an enum value would break existing databases without a manual migration);
  integration tests with a database (need Maven); OCR (the integration point `TextExtractor` exists; scans are entered manually).
- Frontend: no change is required (additive JSON). The new endpoints and fields can be used from Angular later.
