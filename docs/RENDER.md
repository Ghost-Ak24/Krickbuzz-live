# Deploy Krikbuzz Live on Render

Use this guide for the backend. The existing React app stays on Vercel. You can check the backend before connecting the website.

The [Blueprint](../render.yaml) creates one free Docker web service and one free private Key Value instance in Singapore. Render handles HTTPS and WebSockets. You don’t need an Azure VM, Caddy, SSH, port forwarding or the VM archive. You **do** need a persistent MySQL 8 database.

**Plan for a cold start.** [Render Free](https://render.com/docs/free) can spin down after 15 minutes without inbound traffic. Waking the service can take about a minute. The simulator pauses during sleep. Free Key Value can lose transient data on restart, including chat rate windows. MySQL retains accounts, scores and predictions. This setup has one application instance and no failover.

## 1. Prepare MySQL

Use a managed MySQL 8.4 server with an internet-reachable DNS name and a TLS certificate trusted by Java 21. Place it near Singapore to keep database calls short. Only allow the required client addresses through its firewall.

If you want to use your student credit, [Azure Database for MySQL Flexible Server](https://learn.microsoft.com/en-us/azure/mysql/flexible-server/quickstart-create-server-portal) is one option. Check the subscription, estimated compute, storage and outbound traffic charges before creating it. The Render plan does not cover MySQL. Keep [TLS enforcement](https://learn.microsoft.com/en-us/azure/mysql/flexible-server/how-to-connect-tls-ssl) enabled. Use a supported region and review the smallest suitable burstable option.

1. Allow your current IP temporarily if you need to connect from a desktop database client. Connect over verified TLS as the database administrator.
2. Create an empty database and a dedicated account. Replace the password placeholder privately. Run this once on a new server.

```sql
CREATE DATABASE krikbuzz CHARACTER SET utf8mb4;
CREATE USER 'krikbuzz_app'@'%' IDENTIFIED BY '<unique generated password>' REQUIRE SSL;
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON krikbuzz.* TO 'krikbuzz_app'@'%';
```

3. Keep the provider firewall restricted even though MySQL permits this user from changing hosts. Remove temporary laptop access when finished. You’ll add Render’s outbound ranges in step 2.
4. Save the database hostname and app credentials privately. Flyway runs the [migrations](../backend/src/main/resources/db/migration) and seeds the match when Spring Boot starts. A new database starts with no fan accounts. Don’t import the local `.env` or point the app at an unrelated schema.

The [Render profile](../backend/src/main/resources/application-render.yml) uses `sslMode=VERIFY_IDENTITY`. Supply the exact hostname on the certificate. For a provider with a private CA, configure its trust chain before deploying. Leave certificate checks enabled.

## 2. Create the Render services

1. Review and manually publish the backend and repository-root `render.yaml` to your Git provider. Include `backend/Dockerfile`, `backend/.dockerignore`, `backend/pom.xml` and all of `backend/src/main/`. Keep secrets and generated archives out of Git.
2. Open the [Render dashboard](https://dashboard.render.com/), select **New → Blueprint** and connect that repository and branch. Keep the Blueprint path at `render.yaml`. The [Blueprint](https://render.com/docs/blueprint-spec) selects `backend` as the Docker build root.
3. Confirm that both plans show **Free**. Only one free Key Value instance is allowed per workspace. If you already have one, review the plan before continuing. To reuse a compatible, same-region instance, omit the new Key Value service and replace the `REDIS_URL` reference with a private `sync: false` input for its internal URL.
4. Fill in these four fields. The examples are placeholders.

| Input | What to enter |
| --- | --- |
| `MYSQL_HOST` | Database DNS name alone, such as `your-server.mysql.database.azure.com` |
| `MYSQL_APP_USER` | `krikbuzz_app` |
| `MYSQL_PASSWORD` | The dedicated account’s password |
| `CORS_ALLOWED_ORIGINS` | The exact website origin, such as `https://your-project.vercel.app`, with no trailing slash or path |

If your website doesn’t yet have a URL, use `https://pending.invalid` for backend checks. Replace it with the production origin before testing browser connections. The Blueprint assumes port `3306` and database `krikbuzz`. Change those two values in the Blueprint before deploying if your provider uses different values.

5. Apply the Blueprint. Once the web service appears, open **krikbuzz-api → Connect → Outbound**. Add **all** [listed IP ranges](https://render.com/docs/outbound-ip-addresses) to the MySQL firewall. If the provider needs start and end addresses, convert each CIDR range to its first and last IPv4 addresses. These ranges are shared with other Render customers. Keep the database password private.
6. If the first start failed while the firewall was closed, save the firewall rules and choose **Manual Deploy → Deploy latest commit**. Check the logs for successful Flyway migrations and `Started KrikbuzzApplication`. Copy the exact onrender.com URL from the dashboard.

Render supplies `PORT`, the Blueprint generates `JWT_SECRET` once and `REDIS_URL` comes from the internal Key Value connection. Keep the signing key stable across deployments. The [Dockerfile](../backend/Dockerfile) activates the `render` profile and runs Java as a non-root user. No start command or separate migration command is needed. Code auto-deploy is off. Review Blueprint changes separately when syncing.

## 3. Verify the backend first

In PowerShell replace the example URL with the one Render assigned. Omit the trailing slash.

```powershell
$api = 'https://your-service.onrender.com'
curl.exe -fsS "$api/api/health"
$score = "$api/api/matches/demo/scorecard"
$before = (Invoke-RestMethod $score).asOfSeq
Start-Sleep -Seconds 25
$after = (Invoke-RestMethod $score).asOfSeq
"Delivery sequence $before to $after"
```

Expect `{"status":"ok"}` and a rising sequence during active play. Retry after an innings break. Health alone only confirms the HTTP server responds. If the sequence stays fixed, check the logs for database or Redis errors. `/api/ready` is internal and should stay inaccessible from the internet.

## Enable Groq and wicket alerts

The first deploy uses HYBRID with external calls disabled. Scores, templates and predictions work. Questions requiring Groq and moderated chat can return 503 until you enable the provider. Never use mock moderation for public chat.

Under **krikbuzz-api → Environment**, add the private values below and save together when you want live requests.

| Setting | Value |
| --- | --- |
| `AI_EXTERNAL_ENABLED` | `true` |
| `GROQ_COMMENTARY_API_KEY` | Your commentary and summary key |
| `GROQ_QA_API_KEY` | Your Ask the Match key |
| `GROQ_MODERATION_API_KEY` | Your chat moderation key |

Daily limits are 500 commentary attempts including 25 reserved for summaries, 250 questions and 500 moderation attempts. Review them in `render.yaml` against your Groq allowance. Commentary requests require a viewer and a four, six or wicket. Innings summaries are separate and can use credits without viewers. Set `AI_EXTERNAL_ENABLED=false` to stop external AI calls.

For push alerts add `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY`, `VAPID_SUBJECT` and `PUSH_STORAGE_KEY` as a complete, stable set. See [wicket alerts](DEPLOYMENT.md#wicket-alerts) for key generation. Back these up securely. Keep the private keys off Vercel.

## Connect the existing website when ready

The existing frontend expects one public Vercel production setting, `VITE_BACKEND_ORIGIN`, equal to your Render HTTPS origin without `/api` or a trailing slash. If that value changes, the website needs a new build. No frontend source edits are required. Vercel forwards `/api` requests to keep the session cookie on the website origin. The browser connects directly to Render for `wss://your-service.onrender.com/ws`.

- Open the website, register a fan and refresh. The session should survive the refresh.
- Check **Developer Tools → Network → WS** for a `101` upgrade and new deliveries. A 403 usually means the website origin differs from `CORS_ALLOWED_ORIGINS`.
- Predict the next over and watch it settle. If you enabled live Groq, test a chat message and one match question. These can use credits.
- If the API works directly but the website fails, check the website’s `/api/health` response and its deployed backend origin. Never put database or Groq credentials in a `VITE_` variable.

## Keep the demo available

Before showing the project, open the health URL, then the match, and confirm that deliveries are coming through. Monitor memory, Render usage and MySQL storage. The simulator writes history while running, and remote database calls consume network traffic. Back up MySQL before migrations. For uninterrupted matches, use always-on compute and recheck costs. [Render Free limits](https://render.com/docs/free) also cover outbound traffic and included instance hours.
