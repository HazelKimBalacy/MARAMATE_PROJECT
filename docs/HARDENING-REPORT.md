# IT342 – Project Hardening Report
### Core Feature and External Integrations

> PDF version: `docs/MaraMate-Balacy-HazelKim-G01-Hardening.pdf`. Screenshots: `docs/hardening-screenshots/`.

## Project Information

| | |
|---|---|
| System Name | MaraMate |
| Student Name | Balacy, Hazel Kim |
| Section | IT342-G01 |
| Core Feature Hardened | Marathon Reservation, Payment, and QR Ticketing |
| External System 1 | PayMongo API – checkout payments (`PayMongoProvider`) |
| External System 2 | TMDB (The Movie Database) API – film search and details for lineups (`TmdbClient`) |
| (Also hardened) | Semaphore SMS API – notifications (`SemaphoreSmsGateway`) |
| GitHub Repository | https://github.com/HazelKimBalacy/MARAMATE_PROJECT |
| Date Submitted | 12/09/2026 |

## 1. Previous Issues Resolved

| Issue ID | Description | Fix Applied | Status | PR Link |
|---|---|---|---|---|
| ISS-01 | Live PostgreSQL and external payment/email/SMS/TMDB integrations were not verified; tests use H2, payment defaults to simulated, SMS is log-only without a key. | Each integration is now proven to fail safely through the app itself: `ExternalIntegrationFailureTests` (PayMongo and TMDB configured but unreachable → 503, no half-saved payment, seat hold kept) and `IntegrationResilienceTests` (hung server cut off by the read timeout, provider HTTP 500, garbage replies). Failure logs now name the cause instead of `null`. `.env.example` lists every key. | **Partially fixed / Open** – resilience is fixed and tested. A *live* run against real PayMongo/TMDB/Semaphore and Supabase needs private test credentials, which cannot be committed or used in CI; it stays a manual acceptance step (see §6). | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/18, https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/19 |
| ISS-02 | Vite production build produced a 756.76 kB JS chunk (> 500 kB warning). | `frontend/vite.config.js`: vendor libraries split into cached chunks (React, QR scanner, QR generator). Largest chunk is now 368 kB; the warning is gone. | **Fixed** | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/13 |

## 2. Hardening Checklist

### 2.1 Validation and Error Handling

| Item | Status | Evidence |
|---|---|---|
| Bean Validation on request DTOs | Done | `dto/RegisterRequest.java`, `LoginRequest`, `ReservationDtos.CreateReservationRequest`, `AdminDtos.StaffRequest`, `EventDtos`, `VenueDtos`; `@Valid` on every `@RequestBody` in `controller/*`. Test: `HardeningTests.register_invalidEmailAndShortPassword_returns400WithFieldErrors` |
| Business rules in the service layer | Done | No double booking: unique active-seat key + 409 in `ReservationService.create` (`ReservationFlowTests.manyUsersRacingForOneSeatProduceExactlyOneReservation`); only pending reservations can be cancelled (409); paid reservations can't be paid twice; only valid future events can be published (`EventService.publish`); 30-minute hold expiry (`MaintenanceJobs`). |
| Global exception handler returns consistent JSON | Done | `exception/ApiExceptionHandler.java` (existing) + `exception/HardeningExceptionHandler.java` (404/405/409/415) + `exception/UnhandledExceptionResolver.java` (500). All return `{ "message", "fieldErrors"? }`. 401/403 from `security/JsonSecurityErrors.java`. |
| Correct HTTP status codes (400, 401, 403, 404, 409, 500) | Done | `ErrorHandlingTests` (404, 405, 409, 415, 500, 400), `AccessControlTests` (401, 403), `HardeningTests` (400, 401, 403, 404), `ReservationFlowTests` (409) |
| No stack traces / internal details in responses | Done | `server.error.include-stacktrace=never` etc. in `application.properties`; `ErrorHandlingTests.unexpectedBug_returns500WithGenericMessage_andNoStackTraceOrInternals`, `databaseConstraintViolation_returns409WithoutSql` |
| React shows error/success messages and loading states | Done | `components/ui.jsx` (`ErrorBanner`, `OkBanner`, `Loading`), `hooks.js` `useLoad`; used in every page (e.g. `pages/MyReservations.jsx`, `pages/EventDetail.jsx`); field errors from the API shown under inputs (`components/Field.jsx`). |
| React Not Found page for unknown routes | Done | `frontend/src/pages/NotFound.jsx`, catch-all route in `frontend/src/App.jsx` |

### 2.2 Security and Access Control

| Item | Status | Evidence |
|---|---|---|
| Spring Security protects every core endpoint | Done | `security/SecurityConfig.java` – stateless JWT resource server, `anyRequest().authenticated()`; only login/register/password-reset, public event browsing and the signed PayMongo webhook are open. `AccessControlTests.protectedRoutesRejectAnonymousWith401` |
| Role checks enforced in the backend | Done | `SecurityConfig` role rules: `/api/reservations/**` MOVIEGOER, `/api/organizer/**` ORGANIZER, `/api/checkin/**` staff/organizer/admin, `/api/admin/**` ADMIN. `AccessControlTests.rolesAreSeparated`, `HardeningTests.moviegoer_callingOrganizerEndpoint_returns403` |
| No access to another user's record by changing the ID | Done | User id always comes from the token (`controller/Principals.java`); `ReservationService.owned` returns 404 for others' reservations; organizer services check venue/event ownership; check-in restricted to own events (403). `HardeningTests.getReservation_otherUser_returns404`, `cancelReservation_otherUser_returns404_andOwnerReservationStaysPending`, `PaginationAndIntegrityTests.myReservationsPaged_returnsOnlyMyRecords_inPages` |
| Passwords hashed with BCrypt | Done | `SecurityConfig.passwordEncoder()` → `BCryptPasswordEncoder(10)`; `AuthServiceTests` |
| Tokens expire; React redirects to login | Done | JWT `exp` = 8 h (`JwtService`, `maramate.jwt.expiry-hours`); suspended accounts rejected immediately (`ActiveUserJwtConverter`, `AccessControlTests.suspendedAccountTokenStopsWorking`). React: `components/SessionWatcher.jsx` logs out at `exp` or on any 401 and redirects to `/login` with "Your session has expired". |
| CORS limited to the frontend origin | Done | `SecurityConfig.corsConfigurationSource` – single origin from `CORS_ORIGIN` (default `http://localhost:5173`), no `*` |
| Secrets in environment variables | Done | `application.properties` reads `DB_PASSWORD`, `JWT_SECRET`, `PAYMONGO_SECRET_KEY`, `TMDB_API_KEY`, `SEMAPHORE_API_KEY`, `MAIL_PASSWORD` from env; `.env` ignored in `.gitignore`; `.env.example` has empty values; no keys in `frontend/src`. |
| API responses use DTOs | Done | `dto/UserResponse`, `ReservationView`, `AdminUserView`, etc. – no entity is returned. `HardeningTests.register_validRequest_returns201_andHidesPasswordHash`, `PaginationAndIntegrityTests` asserts no `passwordHash` |

### 2.3 Data Integrity and Database

| Item | Status | Evidence |
|---|---|---|
| Entity and DB constraints | Done | `model/User.java` (`email` unique, lengths, not-null), `Reservation.reference` unique, `ReservationSeat.activeKey` unique (prevents double booking at DB level), `Reservation.activeRoomKey` unique; violations become 409 (`HardeningExceptionHandler`) |
| Multi-step operations use @Transactional | Done | `ReservationService.cancel`, `AdminService.approve/suspend/...`, `PaymentService` (TransactionTemplate per step, provider call outside the transaction); **added** `@Transactional` on `AdminService.createStaff` so the account and its audit entry are saved together. `PaginationAndIntegrityTests.duplicateStaffEmail_returns409_andCreatesNoSecondAccount` |
| Correct cascade and delete behavior | Done | No cascading deletes by design: venues are deactivated (`VenueService.deactivate`), reservations are cancelled/expired (status change, seats released), rooms with reservations cannot be removed (`VenueService.deleteRoom` → 409). Payment and ticket history is never lost. |
| List endpoints paginated | Done | `controller/PagedListController.java`: `/api/events/paged`, `/api/reservations/paged`, `/api/organizer/events/paged`, `/api/admin/{users,payments,sms-logs,audit-logs}/paged` (`?page=0&size=20`, max 100). Admin logs were already capped at 500. `PaginationAndIntegrityTests` |
| Duplicate submissions prevented | Done | Buttons disabled while saving (`disabled={busy}` in `Login`, `EventDetail`, `ReservationDetail`, `EventEditor`, `VenueEditor`, `AdminHome`, …). Backend: unique seat keys, "already paid" check, PayMongo checkout reused for a pending payment (`PaymentService.startPayment`), unique email. |
| Delete actions confirmed in React | Done | `components/ui.jsx` `ConfirmButton` (two-step) used for cancel reservation, cancel marathon, remove film, remove room |

### 2.4 External Integration Resilience

**External System 1: PayMongo (payments)**

| Item | Status | Evidence |
|---|---|---|
| Called from the app itself | Done | `POST /api/reservations/{id}/pay` → `PaymentService.startPayment` → `PayMongoProvider.createCheckout`; `sync-payment` → `lookupPaid`; webhook `POST /api/webhooks/paymongo` (HMAC verified) |
| Connect and read timeouts | Done | `util/HttpCalls.java`: connect 5 s, read 10 s (GET) / 15 s (POST) |
| App does not crash when down or slow | Done | `ExternalIntegrationFailureTests.payMongoDown_payEndpointReturns503_andSavesNoPaymentAndKeepsTheHold`, `appKeepsServingOtherRequestsWhileProvidersAreDown`; `IntegrationResilienceTests.providerAnswers500_…`, `providerAnswersGarbage_…` |
| Clear message / fallback for the user | Done | 503 "We could not reach the payment service. Please try again in a moment."; the seat hold stays so the user can retry; simulated mode when no key is set |
| Errors logged on the backend | Done | `PayMongoProvider` `log.error/warn`; `HttpCalls.describe` names the cause (e.g. `HttpTimeoutException … (GET host/path)`) |
| API key in env vars, backend only | Done | `PAYMONGO_SECRET_KEY`, `PAYMONGO_WEBHOOK_SECRET`; React only receives the hosted checkout URL |

**External System 2: TMDB (film data)**

| Item | Status | Evidence |
|---|---|---|
| Called from the app itself | Done | Organizer lineup editor → `GET /api/organizer/tmdb/search`, film details when adding a film (`EventService` → `TmdbClient`) |
| Connect and read timeouts | Done | `util/HttpCalls.java` (connect 5 s, read 10 s); `IntegrationResilienceTests.slowProvider_isCutOffByTheReadTimeout_andTheUserGets503` |
| App does not crash when down or slow | Done | `ExternalIntegrationFailureTests.tmdbDown_movieSearchReturns503WithManualEntryFallbackMessage`; `HardeningTests.tmdb_noKeyOrUnreachable_returns503WithManualEntryFallback` |
| Clear message / fallback | Done | "Movie search is unavailable right now… Add the film manually instead." Manual film entry always works (FR-019); `/api/config` tells React whether search is enabled |
| Errors logged on the backend | Done | `TmdbClient.fetch` `log.warn` with status/cause; API key never logged (`IntegrationResilienceTests.connectionFailure_isLoggedWithItsCause_butNeverWithTheApiKey`) |
| API key in env vars, backend only | Done | `TMDB_API_KEY`; React calls only MaraMate's API |

*(Semaphore SMS is hardened the same way: `HardeningTests.semaphore_unreachable_…`, `IntegrationResilienceTests` – failures are stored and retried by `SmsService`, never block a reservation.)*

## 3. Automated Tests

| No. | Test Name | What it checks | Expected Result | Pass/Fail |
|---|---|---|---|---|
| 1 | `HardeningTests.register_validRequest_returns201_andHidesPasswordHash` | Valid request is saved; DTO hides hash | 201, no `passwordHash` | Pass |
| 2 | `HardeningTests.register_invalidEmailAndShortPassword_returns400WithFieldErrors` | Bean Validation | 400 + field errors | Pass |
| 3 | `HardeningTests.getReservations_noToken_returns401JsonWithoutInternalDetails` | Unauthenticated access blocked | 401 JSON | Pass |
| 4 | `HardeningTests.getReservation_otherUser_returns404` | Another user's reservation | 404 | Pass |
| 5 | `ExternalIntegrationFailureTests.payMongoDown_payEndpointReturns503_andSavesNoPaymentAndKeepsTheHold` | PayMongo down, through `/pay` | 503 friendly message, no payment row | Pass |
| 6 | `ExternalIntegrationFailureTests.tmdbDown_movieSearchReturns503WithManualEntryFallbackMessage` | TMDB down, through the API | 503 + manual-entry message | Pass |
| 7 | `IntegrationResilienceTests.slowProvider_isCutOffByTheReadTimeout_andTheUserGets503` | Read timeout on a hung provider | 503 in < 14 s | Pass |
| 8 | `HardeningTests.moviegoer_callingOrganizerEndpoint_returns403` | Backend role check | 403 | Pass |
| 9 | `HardeningTests.cancelReservation_otherUser_returns404_andOwnerReservationStaysPending` | IDOR on a write | 404, record unchanged | Pass |
| 10 | `ErrorHandlingTests.unexpectedBug_returns500WithGenericMessage_andNoStackTraceOrInternals` | 500 safety net | 500, generic message, no trace | Pass |
| 11 | `ErrorHandlingTests.databaseConstraintViolation_returns409WithoutSql` | DB conflict | 409, no SQL | Pass |
| 12 | `ReservationFlowTests.manyUsersRacingForOneSeatProduceExactlyOneReservation` | No double booking under concurrency | 1 winner, others 409 | Pass |
| 13 | `PaginationAndIntegrityTests.myReservationsPaged_returnsOnlyMyRecords_inPages` | Pagination + ownership | correct pages, others see 0 | Pass |
| 14 | `AccessControlTests.suspendedAccountTokenStopsWorking` | Revoked session | 401 | Pass |

Test location: `src/test/java/edu/cit/balacy/MaraMate/` (`HardeningTests`, `ErrorHandlingTests`, `ExternalIntegrationFailureTests`, `IntegrationResilienceTests`, `PaginationAndIntegrityTests`, `AccessControlTests`, `ReservationFlowTests`, `service/AuthServiceTests`, `util/UtilTests`, `MaraMateApplicationTests`)

Test run result: **Tests run: 54, Failures: 0, Errors: 0, Skipped: 0 — BUILD SUCCESS** (`./mvnw test`, H2 in-memory database)

![./mvnw test output](hardening-screenshots/0-mvnw-test-output.png)

## 4. Branches and Pull Requests

| Branch | Merged Into | Pull Request Link | What it contains |
|---|---|---|---|
| fix/gitignore-secrets | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/12 | Repaired `.gitignore`, ignores `.env`, adds `.env.example` and Unix `mvnw` |
| fix/iss-02-bundle-size | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/13 | ISS-02: vendor chunk splitting, largest chunk 368 kB |
| hardening/error-handling | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/14 | 404/405/409/415/500 JSON handlers, no stack traces, `ErrorHandlingTests` |
| hardening/data-integrity | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/16 | Paginated list endpoints, `@Transactional` staff creation, `PaginationAndIntegrityTests` |
| hardening/frontend-session | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/17 | Not Found page, session-expiry redirect to login |
| hardening/integration-resilience | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/18 | Descriptive outbound-call failure logs, `IntegrationResilienceTests` |
| test/core-feature-tests | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/19 | `HardeningTests`, `ExternalIntegrationFailureTests` |
| docs/hardening-report | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/20 | This report, README test instructions |
| docs/hardening-report-pdf | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/21 | Report PDF, evidence screenshots, PR links |
| fix/sync-main-into-develop | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/23 | Merged main into develop so develop could merge into main (history only) |
| docs/hardening-report-final | develop | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pulls?q=is%3Apr+head%3Adocs%2Fhardening-report-final | Final report: complete branch and PR list |
| develop | main | https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/15, https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pull/22, final: https://github.com/HazelKimBalacy/MARAMATE_PROJECT/pulls?q=is%3Apr+base%3Amain+head%3Adevelop | Hardened release |

## 5. Evidence Screenshots

![Screenshot 1 – validation error in React](hardening-screenshots/1-validation-error.png)

![Screenshot 2 – another user's reservation blocked](hardening-screenshots/2-blocked-access.png)

![Screenshot 3a – 401 JSON](hardening-screenshots/3a-json-401.png)

![Screenshot 3b – 404 JSON](hardening-screenshots/3b-json-404.png)

![Screenshot 4 – TMDB unavailable, manual-entry fallback](hardening-screenshots/4-external-failure.png)

![Screenshot 5 – Not Found page](hardening-screenshots/5-not-found.png)

## 6. Remaining Tasks

| No. | Task | Description | Priority | Target Date |
|---|---|---|---|---|
| 1 | Live acceptance run (ISS-01) | With private test keys in env vars, run organizer → reservation → PayMongo test payment → QR → check-in against Supabase; confirm TMDB search and Semaphore SMS. | High | 12/15/2026 |
| 2 | Use paged endpoints in React | Switch My Reservations and the admin log tables to the new `/paged` endpoints with next/previous controls. | Medium | 12/20/2026 |
| 3 | Route-level code splitting | Lazy-load the check-in page so the QR scanner library loads only for door staff. | Low | 12/20/2026 |

## 7. Outstanding Issues

| Issue ID | Description | Steps to Reproduce | Severity | Status / Workaround |
|---|---|---|---|---|
| ISS-03 | Live provider/database acceptance not yet run with real credentials (resilience is fixed and tested). | Configure real test keys and Supabase, run the full flow. | Minor | Simulated payment and log-only SMS work without keys; failures are handled safely. |

## 8. Test Accounts

| Role | Username / Email | Password |
|---|---|---|
| Admin | admin@maramate.test (from BOOTSTRAP_ADMIN_EMAIL) | Admin@12345 |
| Organizer | organizer@maramate.test | Organizer@123 |
| Moviegoer | moviegoer@maramate.test | Moviegoer@123 |
| Moviegoer (second user) | moviegoer2@maramate.test | Moviegoer@123 |
| Check-in Staff | staff@maramate.test (created by admin) | Staff@12345 |

## 9. Declaration

I declare that the work described in this report is my own, that it is accurately reflected in my GitHub repository, and that all remaining tasks and known issues are disclosed above.

Name: Hazel Kim Balacy

Date: 12/09/2026
