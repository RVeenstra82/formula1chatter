# Deployment Guide - Facebook OAuth Setup

## Overview
This guide explains how to deploy the Formula 1 Chatter Championship application with working Facebook OAuth authentication on Vercel (frontend) and Render (backend).

## Prerequisites
1. Facebook Developer Account
2. Vercel Account
3. Render Account
4. Neon Account (free PostgreSQL — see [Step 2b](#step-2b-database-on-neon))

## Step 1: Facebook App Configuration

### 1.1 Create Facebook App
1. Go to [Facebook Developers](https://developers.facebook.com/)
2. Create a new app or use an existing one
3. Add the "Facebook Login" product to your app

### 1.2 Configure OAuth Settings
1. Go to Facebook Login > Settings
2. Add these Valid OAuth Redirect URIs:
   ```
   https://formula1chatter.vercel.app/api/login/oauth2/code/facebook
   https://formula1chatter-1s2r.onrender.com/api/login/oauth2/code/facebook
   http://localhost:8090/api/login/oauth2/code/facebook
   ```
3. **Important**: The backend will redirect to `https://formula1chatter.vercel.app/` after successful login

### 1.3 Get App Credentials
1. Go to Settings > Basic
2. Note down your App ID and App Secret
3. These will be used as `FACEBOOK_CLIENT_ID` and `FACEBOOK_CLIENT_SECRET`

## Step 2: Render Backend Deployment

Render has **no native Java runtime** — JVM services build from a Dockerfile. `backend/Dockerfile`
builds the jar and runs it on a JRE image, sized for the 512 MB free instance.

### 2.1 Deploy to Render

**Option A — Blueprint (recommended).** `render.yaml` in the repository root declares the service
with the correct runtime, region, health check and JVM settings.

1. In Render: **New → Blueprint**
2. Connect the GitHub repository and select it
3. Render reads `render.yaml` and shows the service it will create
4. Fill in the values marked `sync: false` (see [2.2](#22-set-environment-variables)) and apply

**Option B — Manual web service.** If you configure the service by hand instead:

| Setting | Value |
|---|---|
| **Language / Runtime** | Docker |
| **Root Directory** | `backend` |
| **Dockerfile Path** | `./Dockerfile` (relative to the root directory) |
| **Region** | Frankfurt (same region as the Neon project) |
| **Health Check Path** | `/api/health` |
| **Instance Type** | Free |

Setting the root directory to `backend` matters: the Dockerfile does `COPY . .` and expects the
Gradle project at the root of the build context. Leaving it empty makes the build context the
whole repository, so Gradle finds no `build.gradle.kts` and the frontend is copied into the image
for nothing. It also limits deploys to commits that touch `backend/`.

### 2.2 Set Environment Variables
Add these environment variables in Render:
```
SPRING_PROFILES_ACTIVE=render
FACEBOOK_CLIENT_ID=your-facebook-app-id
FACEBOOK_CLIENT_SECRET=your-facebook-app-secret
JWT_SECRET=a-long-random-secret-of-at-least-32-bytes
DATABASE_URL=your-neon-connection-string
```

`JWT_SECRET` is fed to `Keys.hmacShaKeyFor`, which rejects anything shorter than 32 bytes.
Replacing it later invalidates every issued token and logs all users out.

### 2.3 Database Setup

**Do not use Render's free PostgreSQL.** It expires 30 days after creation and the data is deleted
two weeks later, which silently wipes the `users` table and forces everyone to register again. Use
Neon instead — see [Step 2b](#step-2b-database-on-neon).

The application creates its tables automatically on first run (`ddl-auto: update`), so a fresh
database needs no migration script.

A database that already holds data is a different matter: `ddl-auto: update` only ever *adds*. It
cannot drop a `NOT NULL`, and adding a `NOT NULL` column to a table with rows fails outright.
Changes of that kind ship as a script in `backend/db/`, to be run against the database **before**
the deploy. The email sign-in release needs `backend/db/2026-12-24-email-auth.sql`; it is
idempotent.

### 2.4 Email Sign-In (SMTP)

Registration with an email address needs an SMTP server for the confirmation and password-reset
mails. Any provider works; a free tier is plenty for this app's volume (Brevo allows 300 mails a
day).

```
SPRING_MAIL_HOST=smtp-relay.brevo.com
SPRING_MAIL_PORT=587
SPRING_MAIL_USERNAME=your-smtp-login
SPRING_MAIL_PASSWORD=your-smtp-key
MAIL_FROM=F1 Chatter <no-reply@your-domain>
```

- `SPRING_MAIL_HOST` is the switch. While it is unset, the app logs each link instead of sending
  it, which is what local development and CI use. Setting it to an empty string is **not** the same
  as leaving it out: Spring Boot then builds a mail sender that cannot connect.
- `MAIL_FROM` must be on a domain whose SPF and DKIM records point at the SMTP provider, or the
  mails land in spam.

## Step 2b: Database on Neon

[Neon](https://neon.tech) offers a permanently free Postgres tier (1 GB storage per project, no
credit card required) that does not expire.

### 2b.1 Create the database
1. Sign up at [neon.tech](https://neon.tech) and create a project
2. Pick the region closest to your Render service (`eu-central-1` for Frankfurt)
3. Copy the connection string from the dashboard. It looks like:
   ```
   postgresql://user:password@ep-xxx-yyy.eu-central-1.aws.neon.tech/neondb?sslmode=require&channel_binding=require
   ```
4. Use the **direct** connection string (`DATABASE_URL_UNPOOLED`, host *without* `-pooler`).

   Neon's pooled endpoint is PgBouncer in transaction-pooling mode, which exists for serverless
   runtimes that open a connection per request. This backend is a single Spring Boot instance that
   already pools through HikariCP, so the pooler adds nothing and costs the session-level
   behaviour Hibernate relies on. The direct endpoint allows far more connections than the five
   Hikari is configured for.

### 2b.2 Point the backend at Neon
Fetch the connection string with `neon connection-string` (it is a credential — do not paste it
into a chat or commit it), set it as `DATABASE_URL` in Render, and redeploy. `DatabaseUrlParser`
converts it to a JDBC URL, strips the credentials into separate properties, and drops libpq-only
parameters such as `channel_binding` that the JDBC driver does not understand.

### 2b.3 Migrating existing data (optional)
If the current database still holds data worth keeping:
```bash
pg_dump --no-owner --no-acl "<old-connection-string>" > backup.sql
psql "<neon-connection-string>" < backup.sql
```
Run this **before** day 30 of a free Render database — once expired, it is unreadable until you
upgrade to a paid plan.

### 2b.4 Staying inside the free tier
Neon's free plan allows 100 CU-hours per project per month, and the compute suspends after about
five idle minutes. Holding idle connections open would keep it awake around the clock and burn
that budget, so the `render` profile configures HikariCP with `minimum-idle: 0` and a 60-second
idle timeout. Do not raise those values without checking the CU-hour usage in the Neon dashboard.

## Step 2c: Keeping the Backend Awake

Render's free web services spin down after 15 minutes without traffic. Beyond the ~60 second cold
start that causes, a sleeping JVM means the `@Scheduled` jobs in `DataSyncService` and
`SeasonManagementService` never run — so race results stop being processed and scores stop
updating.

The ping that prevents this comes from **UptimeRobot**, not from GitHub Actions. Both are
described below, because the repository still carries the workflow as a backstop.

### UptimeRobot (the one that actually keeps it awake)

A free UptimeRobot account allows 50 monitors at a 5-minute interval, and — unlike GitHub's
cron — it really does fire on schedule.

1. Create an account at [uptimerobot.com](https://uptimerobot.com) and confirm the address.
2. **+ New monitor**, with:
   - **Monitor type:** HTTP(s)
   - **Friendly name:** `formula1chatter backend`
   - **URL:** `https://formula1chatter-1s2r.onrender.com/api/health`
   - **Monitoring interval:** 5 minutes
   - **Monitor timeout:** 60 seconds — a cold start can take 40 seconds or more, and the
     default 30 would report a false outage every time the service had gone to sleep.
3. Under **Select alert contacts to notify**, tick your email address. You then also hear about
   a real outage, not just about the service dozing off.
4. Save. The first check runs straight away; the monitor should go green within a minute.

Point it at `/api/health` and nothing else. That endpoint touches no database, so Neon's
compute can still suspend between real requests — a monitor hitting `/api/races/next` every
five minutes would keep the database awake too and burn through the Neon free tier.

### GitHub Actions (backstop only)

`.github/workflows/keep-alive.yml` pings the same endpoint. Its schedule says every 10
minutes, but GitHub treats `schedule` as best-effort and drops most runs on a free runner.
Measured over 28–29 December 2026: **4 runs in two days instead of ~288**, with gaps of 7 to
10 hours. During one of those gaps the service was measurably asleep — a request timed out
after 90 seconds, the retry took 36.

So treat it as a free extra chance, not as the mechanism. Add a repository variable
`BACKEND_URL` (Settings → Secrets and variables → Actions → Variables) pointing at your Render
URL; without it the workflow falls back to the same default.

### Instance hours

Keeping the service up around the clock costs ~744 hours in a 31-day month, just inside
Render's 750 free instance-hours **per workspace**. A second free web service in the same
workspace blows that budget. If that happens, pause the UptimeRobot monitor outside race
weekends rather than lowering its interval — a longer interval lets the service sleep without
saving hours worth having.

**Before deploying the email sign-in release**, run
`backend/db/2026-12-24-email-auth.sql` against the existing database. Hibernate
runs with `ddl-auto=update`, which only adds things — it cannot drop the
`NOT NULL` on `users.facebook_id`, and adding a `NOT NULL` column to a table
that already has rows fails. The script is idempotent.

## Step 3: Vercel Frontend Deployment

### 3.1 Deploy to Vercel
1. Connect your GitHub repository to Vercel
2. Configure the build settings:
   - **Framework Preset**: Vite
   - **Build Command**: `cd frontend && npm run build`
   - **Output Directory**: `frontend/dist`
   - **Install Command**: `cd frontend && npm install`

### 3.2 Set Environment Variables
Add this environment variable in Vercel:
```
VITE_API_URL=https://formula1chatter-1s2r.onrender.com/api
```

The trailing `/api` is required: the backend serves everything under that context path, and the
API client passes bare paths such as `/races/next`.

### 3.3 When the backend URL changes
Render assigns a new hostname whenever the service is recreated. Three places hold it, and only
one of them is a Vercel setting:

| Where | What |
|---|---|
| Vercel environment variables | `VITE_API_URL` |
| `frontend/vercel.json` | The `Content-Security-Policy` header — both `connect-src` and `img-src` |
| `frontend/src/api/client.ts` | The production fallback used when `VITE_API_URL` is unset |

The CSP is the one that bites. A stale host there makes the browser block every request to the
backend, and it surfaces as a CSP violation in the console rather than a network or CORS error, so
the app simply renders empty. `img-src` matters too — driver photos are proxied through
`/api/images/proxy` on the backend.

Also update the backend's `CORS_ALLOWED_ORIGINS`, the Facebook app's valid OAuth redirect URIs,
and the `BACKEND_URL` repository variable used by the keep-alive workflow.

## Step 4: Testing

### 4.1 Test Facebook Login
1. Visit your Vercel frontend URL
2. Click "Login with Facebook"
3. Complete the OAuth flow
4. Verify you're redirected back and logged in

### 4.2 Common Issues

#### Issue: "Invalid OAuth redirect URI"
- **Solution**: Double-check the redirect URIs in Facebook app settings
- Make sure the URLs match exactly (including protocol and path)

#### Issue: "App not configured for OAuth"
- **Solution**: Ensure Facebook Login product is added to your app
- Check that your app is in "Live" mode (not development)

#### Issue: CORS errors
- **Solution**: Verify the CORS configuration in `SecurityConfig.kt`
- Check that your frontend domain is in the allowed origins list

#### Issue: Session not persisting
- **Solution**: Ensure `withCredentials: true` is set in the API client
- Check that cookies are being set correctly

## Step 5: Production Considerations

### 5.1 Security
- Use HTTPS for all production URLs
- Keep your Facebook App Secret secure
- Regularly rotate API keys

### 5.2 Monitoring
- Set up logging in Render
- Monitor Facebook app usage
- Track authentication success/failure rates

### 5.3 Scaling
- Consider using a CDN for static assets
- Monitor database performance
- Set up auto-scaling if needed

## Troubleshooting

### Facebook Login Not Working
1. Check browser console for errors
2. Verify environment variables are set correctly
3. Test with a fresh browser session
4. Check Facebook app status and permissions

### Backend Connection Issues
1. Verify the `VITE_API_URL` is correct
2. Check Render service logs
3. Ensure the backend is running and accessible
4. Test API endpoints directly

### Database Issues
1. Check database connection string
2. Verify database is accessible from Render
3. Check for migration errors in logs
4. Ensure database has proper permissions

#### Issue: all users are suddenly gone / everyone has to register again
- **Cause**: a Render free PostgreSQL database expired and was deleted (30 days after creation,
  plus a 14-day grace period during which it is already unreadable)
- **Solution**: move to Neon — see [Step 2b](#step-2b-database-on-neon)

#### Issue: `Unsupported property name` or a malformed JDBC URL on startup
- **Cause**: a connection string with libpq-only parameters was passed through unchanged
- **Solution**: the backend strips these in `DatabaseUrlParser`; check the "Resolved JDBC URL" log
  line on startup and add the offending parameter to `UNSUPPORTED_JDBC_PARAMS` if a new one appears

#### Issue: Docker build fails on `COPY /app/build/libs/*.jar app.jar`
- **Cause**: Gradle produced both `f1chatter-backend-<version>.jar` and a `-plain.jar`, and Docker
  refuses a multi-file `COPY` to a single destination filename
- **Solution**: the `jar` task is disabled in `backend/build.gradle.kts`, leaving only the
  executable bootJar. Verify with `./gradlew clean bootJar && ls backend/build/libs/`

#### Issue: Neon compute runs out of CU-hours before the month ends
- **Cause**: connections are being held open, preventing scale-to-zero
- **Solution**: verify `minimum-idle: 0` in `application-render.yml`, and confirm nothing (a
  monitor, an uptime checker) is polling an endpoint that queries the database
