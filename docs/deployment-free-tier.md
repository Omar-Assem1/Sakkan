# Free-Tier Production Deployment Guide (Vercel + Render + Supabase)

This guide deploys Sakan completely free with **no credit card required**:

| Layer | Host | Free Tier Limits |
|---|---|---|
| **Frontend (Angular 22 SPA)** | [Vercel](https://vercel.com) | Always-on CDN, free HTTPS, 100 GB bandwidth/mo |
| **Backend (Spring Boot 4 / Java 21 Docker)** | [Render Free](https://render.com) | 512 MB RAM, 0.1 vCPU, 750 hrs/mo (sleeps after 15 min idle) |
| **Database (PostgreSQL 16)** | [Supabase Free](https://supabase.com) | 500 MB DB, `pg_trgm` + `btree_gist` supported (pauses after 7 days idle) |
| **Property Images** | Supabase Storage (same project) | 1 GB persistent object storage (private bucket) |

All three services are already wired in this repository via:
- [`render.yaml`](../render.yaml) — Render Docker Blueprint
- [`frontend/vercel.json`](../frontend/vercel.json) — Vercel SPA routing and cache headers
- [`frontend/scripts/write-api-config.mjs`](../frontend/scripts/write-api-config.mjs) — Injects `API_BASE_URL` at build time
- [`SupabaseImageStorage.java`](../backend/src/main/java/com/sakan/property/storage/SupabaseImageStorage.java) — Persists uploaded images outside Render's ephemeral disk

---

## Step 1 — Set up Supabase (Database + Image Storage)

1. Sign in at [supabase.com](https://supabase.com) and create a **New project** (choose a region close to your Render region, e.g. Frankfurt/EU Central).
2. Save the **Database password** you set — you will need it for `SPRING_DATASOURCE_PASSWORD`.
3. Get your **IPv4 Session Pooler** JDBC connection details:
   - Click **Connect** in the top bar -> select **Session pooler** (port **`5432`**).
   - **Important:**
     - Do **NOT** use the direct connection (`db.<ref>.supabase.co:5432`) — it is IPv6-only and Render Free connects over IPv4.
     - Do **NOT** use the **Transaction pooler** (port **`6543`**) — prepared statements and Flyway advisory locks require **Session** mode (`:5432`).
   - Construct the JDBC URL:
     ```text
     jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require
     ```
     Example:
     ```text
     jdbc:postgresql://aws-0-eu-central-1.pooler.supabase.com:5432/postgres?sslmode=require
     ```
   - Username looks like: `postgres.<project-ref>` (copy the exact user shown by Supabase).
4. Create the **private** image bucket:
   - Go to **Storage** -> **New bucket**.
   - Name: `property-images`
   - **Public bucket**: leave **OFF** (private). The backend enforces listing visibility before streaming bytes through `/api/property-images/{key}`.
5. Copy your API credentials from **Project Settings -> API**:
   - **Project URL** -> `SUPABASE_URL` (e.g. `https://<project-ref>.supabase.co`)
   - **`service_role` secret key** -> `SUPABASE_SERVICE_ROLE_KEY` (keep this strictly server-side on Render; never put it in Vercel or git).

> **Note:** Flyway runs automatically on API startup (`V1`–`V78`), including `CREATE EXTENSION IF NOT EXISTS pg_trgm;` and `CREATE EXTENSION IF NOT EXISTS btree_gist;`, both of which Supabase Free supports out of the box.

---

## Step 2 — Deploy the Backend on Render Free

1. Push your latest code (including `render.yaml`) to GitHub.
2. Sign in at [render.com](https://render.com) with GitHub.
3. Click **New + -> Blueprint**, select your `Sakkan` repository, and choose the `main` branch.
4. Render detects [`render.yaml`](../render.yaml) and configures `sakan-api` with:
   - Free Docker runtime, 512 MB RAM-safe JVM flags (`JAVA_OPTS`), reduced Hikari pool (`DB_POOL_MAX_SIZE=5`), `SWAGGER_ENABLED=false`, and `IMAGE_STORAGE_TYPE=supabase`.
   - `JWT_SECRET` auto-generated securely.
5. Fill in the remaining environment variables before clicking **Apply**:
   - `SPRING_DATASOURCE_URL`: `jdbc:postgresql://<pooler-host>:5432/postgres?sslmode=require`
   - `SPRING_DATASOURCE_USERNAME`: `postgres.<project-ref>`
   - `SPRING_DATASOURCE_PASSWORD`: your Supabase database password
   - `SUPABASE_URL`: `https://<project-ref>.supabase.co`
   - `SUPABASE_SERVICE_ROLE_KEY`: your Supabase `service_role` key
   - `ADMIN_USERNAME`: e.g. `admin`
   - `ADMIN_EMAIL`: your real admin email
   - `ADMIN_PASSWORD`: a strong unique password
   - Temporary placeholders (updated in Step 4 once Vercel gives you your URL):
     - `FRONTEND_URL`: `http://localhost:4200`
     - `CORS_ALLOWED_ORIGINS`: `http://localhost:4200`
     - `GOOGLE_CLIENT_ID`: from Step 4 (or leave blank temporarily until ready)
     - `GOOGLE_CLIENT_SECRET`: from Step 4
     - `GOOGLE_REDIRECT_URI`: `https://<your-render-service>.onrender.com/login/oauth2/code/google`
6. Wait for the first Docker build and Flyway migration to finish, then verify:
   ```text
   https://<your-render-service>.onrender.com/actuator/health
   ```
   It should return `{"status":"UP",...}`.

---

## Step 3 — Deploy the Frontend on Vercel

1. Sign in at [vercel.com](https://vercel.com) with GitHub.
2. Click **Add New -> Project** and import your `Sakkan` repository.
3. Configure:
   - **Root Directory**: `frontend`
   - **Framework Preset**: Angular (Vercel picks up [`frontend/vercel.json`](../frontend/vercel.json) automatically)
4. Add one Environment Variable:
   - Name: `API_BASE_URL`
   - Value: `https://<your-render-service>.onrender.com` (no trailing slash)
5. Click **Deploy**. After the build completes, note your live frontend URL:
   ```text
   https://<your-app>.vercel.app
   ```

---

## Step 4 — Wire CORS and Google Sign-In

### 4a. Update Render environment variables
In Render -> `sakan-api` -> **Environment**, update:
- `FRONTEND_URL` = `https://<your-app>.vercel.app`
- `CORS_ALLOWED_ORIGINS` = `https://<your-app>.vercel.app` *(exact origin, no trailing slash; separate multiple origins with commas)*
- `GOOGLE_REDIRECT_URI` = `https://<your-render-service>.onrender.com/login/oauth2/code/google`

### 4b. Configure Google Cloud Console
1. Open [Google Cloud Console -> APIs & Services -> Credentials](https://console.cloud.google.com/apis/credentials).
2. Create (or edit) an **OAuth 2.0 Client ID** (type: **Web application**):
   - **Authorized JavaScript origins**:
     ```text
     https://<your-app>.vercel.app
     ```
   - **Authorized redirect URIs**:
     ```text
     https://<your-render-service>.onrender.com/login/oauth2/code/google
     ```
3. Under **OAuth consent screen**, publish the app (or add your test emails under Test Users while testing).
4. Copy **Client ID** and **Client Secret** into Render as `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`.
5. Save — Render automatically redeploys with the updated env vars.

> Because `CookieOAuth2AuthorizationRequestRepository` runs behind Render HTTPS and `application.yml` trusts Render's RFC 6598 proxy range (`100.64.0.0/10`), `X-Forwarded-Proto: https` is respected and Google OAuth works across the Vercel frontend and Render backend without needing a shared cookie domain.

---

## Step 5 — Keep Free Services Warm and Smooth

Render Free spins down after 15 minutes of inactivity (~45–60s cold start), and Supabase Free pauses after 7 days of inactivity.

Set up **one free external monitor** (e.g. [cron-job.org](https://cron-job.org) or [UptimeRobot](https://uptimerobot.com)):
- **URL**: `https://<your-render-service>.onrender.com/actuator/health`
- **Method**: `GET`
- **Interval**: every **14 minutes**

Why this works within free tiers:
- Render gives **750 free instance-hours/month** (~31.25 days). Running **one** free web service stays inside the free quota 24/7.
- Because `/actuator/health` checks the database component (`show-components: always`), each ping also generates DB activity and prevents Supabase Free from auto-pausing.

---

## Step 6 — Production Security & Free-Tier Checklist

- [ ] `SPRING_PROFILES_ACTIVE=prod` (no dev demo seeder)
- [ ] `SWAGGER_ENABLED=false` (Swagger/OpenAPI UI disabled in production)
- [ ] `JWT_SECRET` is a strong random secret (auto-generated by Render)
- [ ] `ADMIN_PASSWORD` is NOT `change_me`
- [ ] `CORS_ALLOWED_ORIGINS` contains only exact HTTPS origins (never `*`)
- [ ] Supabase `property-images` bucket is **private**
- [ ] `SUPABASE_SERVICE_ROLE_KEY` is set only on Render (never in Vercel or git)
- [ ] Monitor Supabase DB size (500 MB free limit) and Storage size (1 GB free limit) in the Supabase dashboard
- [ ] Re-check Google Sign-In, property image upload, and page refresh on deep links (e.g. `/listings`, `/auth/sign-in`) after deploy
