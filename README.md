# MaraMate

MaraMate is a movie marathon event and seat reservation system. Increment 3 adds the
core features end to end: venue and seat-map setup, marathon and film lineups,
live seat reservation with database-enforced no-double-booking, a 30-minute payment
hold, PayMongo (or simulated) payment, QR e-tickets, door check-in, an organizer
dashboard with CSV export, SMS notifications, and admin tools. The API is described in
`docs/API-INCREMENT-3.md`. Earlier parts: a React landing page, sign-up/login screens, and a
Spring Boot backend for authentication. User accounts are stored through Spring
Data JPA in PostgreSQL; passwords are BCrypt-hashed and login returns a JWT.

## Requirements

- JDK 17 or newer
- Supabase PostgreSQL
- Node.js and npm

## Run locally (Windows PowerShell)

1. In Supabase, open **Project Settings → Database** and copy your database
   password. The project automatically updates the `users` table when the
   backend connects.

2. In a Command Prompt window, go to the project folder and set the connection
   details. Use your actual database password locally; do not include the
   `user=` or `password=` query parameters in `DB_URL`:

   ```cmd
   cd /d "C:\path\to\MARAMATE_PROJECT-main"
   set "DB_URL=jdbc:postgresql://db.vunkvivmdivrycrkwmpd.supabase.co:5432/postgres?sslmode=require"
   set "DB_USERNAME=postgres"
   set "DB_PASSWORD=YOUR_SUPABASE_DATABASE_PASSWORD"
   .\mvnw.cmd spring-boot:run
   ```

   Replace `C:\path\to\MARAMATE_PROJECT-main` with the actual project folder and
   replace `YOUR_SUPABASE_DATABASE_PASSWORD` with your Supabase database
   password. Keep the password private. The Maven wrapper downloads Maven
   automatically on first use; you do not need to install Maven separately.

   The environment variables override the local defaults in
   `src/main/resources/application.properties`. The default JWT secret is for
   local development only; set `JWT_SECRET` to a private value of at least 32
   characters before deployment. Password recovery sends a one-time link by
   email; configure `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`,
   `MAIL_SMTP_AUTH`, `MAIL_SMTP_STARTTLS`, `MAIL_FROM`, and `FRONTEND_URL` for
   your SMTP provider. The local SMTP default is `localhost:1025`.

3. In a second PowerShell window, start the frontend:

   ```powershell
   Set-Location frontend
   npm.cmd install
   npm.cmd run dev
   ```

   Open <http://localhost:5173>. Vite forwards `/api` requests to the backend at
   <http://localhost:8080>.

## Authentication API

- `POST /api/auth/register` — create a moviegoer or organizer account. Organizer
  accounts start as `PENDING`.
- `POST /api/auth/login` — authenticate and receive a JWT.
- `GET /api/auth/me` — get the authenticated user's profile; send the token as
  `Authorization: Bearer <token>`.
- `PUT /api/auth/me` — validate and update the authenticated user's profile.
- `POST /api/auth/change-password` — change a password after verifying the current password.
- `POST /api/auth/forgot-password` — request an expiring password reset link by email.
- `POST /api/auth/reset-password` — set a new password with the single-use token from the email.

## Increment 3: running the core features

Optional environment variables (all have safe defaults; set them before starting the backend):

| Variable | Purpose |
| --- | --- |
| `BOOTSTRAP_ADMIN_EMAIL`, `BOOTSTRAP_ADMIN_PASSWORD` | Creates the first administrator on startup (password at least 8 characters). Without them no admin exists, so organizers cannot be approved. |
| `PAYMENT_PROVIDER` | `auto` (default), `paymongo` or `simulated`. `auto` uses PayMongo only when `PAYMONGO_SECRET_KEY` is set; otherwise payments are **simulated** (a test button, no real money). |
| `PAYMONGO_SECRET_KEY`, `PAYMONGO_WEBHOOK_SECRET` | PayMongo test or live keys. Point the PayMongo webhook to `POST /api/webhooks/paymongo`. |
| `TMDB_API_KEY` | Enables movie search when building a lineup. Without it, films are entered manually. |
| `SEMAPHORE_API_KEY`, `SEMAPHORE_SENDER_NAME` | Sends real SMS. Without a key, SMS messages are written to the server log and shown in the admin SMS log. |
| `JOBS_ENABLED` | `false` switches off the background timers (reservation expiry, SMS, reminders). |

Try the whole flow with no external accounts:

1. Start the backend with `BOOTSTRAP_ADMIN_EMAIL` and `BOOTSTRAP_ADMIN_PASSWORD` set, and the frontend.
2. Sign up as an organizer, log in as the admin, and approve the organizer under **Admin**.
3. As the organizer: create a venue (seat layout), create a marathon, add films, then **Publish**.
4. Sign up as a moviegoer, open the marathon, pick seats, reserve, and pay with the simulated payment button.
5. Open **My reservations** to see the QR e-ticket. As an organizer, admin or check-in staff, open **Check-in** and scan or type the ticket code.

Run the tests with `.\mvnw.cmd test` (uses an in-memory H2 database).
