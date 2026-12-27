# Krikbuzz Live on Vercel and one Linux VM

The frontend lives on Vercel. Vercel forwards `/api/*` to the VM over HTTPS. The browser connects directly to `wss://api.example.org/ws` for match updates. Caddy terminates TLS and balances both Spring Boot instances. MySQL and Redis sit on a private Docker network.

Use your own names in place of `api.example.org` and `krikbuzz.example.vercel.app` below. Use one stable production frontend origin, without a path or trailing slash. A preview URL is a different origin.

## 1. Prepare the two addresses

- On the VM use Docker Engine with the Compose v2 plugin, Linux AMD64 or ARM64. Allow enough memory for two JVMs, MySQL, Redis and the initial build. Run `docker version` and `docker compose version` as your deployment user.
- Point a public DNS A record for the API hostname to the VM's public IPv4 address. Only add AAAA if IPv6 reaches this host. Allow inbound TCP 80 and 443 in the cloud and VM firewalls. Restrict SSH access to your own address. Keep 3306, 6379, 8080 and the Caddy admin port private.
- In Vercel, select the repository's **frontend** directory as the project root, preset **Vite**, output **dist**. Set **VITE_BACKEND_ORIGIN** to `https://api.example.org` in Production. This value is public. Never put a Groq key, JWT secret, database password or VAPID private key in Vercel. The project's [Vercel configuration](https://vercel.com/docs/project-configuration/vercel-ts) builds the [API rewrite](https://vercel.com/docs/routing/rewrites) from that value.
- Record the actual production URL assigned by Vercel for the next step. A first frontend deployment can show a connection warning until the VM is online. A changed backend origin requires rebuilding the frontend. Use a separate backend for preview environments.

## 2. Create production credentials once

From the project root on your computer, with Node 22.18 or later, run the following **after replacing both addresses**.

```powershell
node infra/production/init.mjs api.example.org https://krikbuzz.example.vercel.app --use-local-groq
```

The optional `--use-local-groq` switch reads only the three Groq key settings from the ignored root environment for use in the new file. Omit the switch to fill in the three blank key fields yourself. The generator refuses to replace an existing file. It creates new database passwords, JWT and subscription storage secrets and a new VAPID pair. Keep a private backup of `infra/production/.env` and use the same file across releases. Never publish it, include it in the source archive or paste expanded Compose output.

Review the suggested **production-only** daily budgets of 500 commentary attempts (25 reserved for summaries), 250 Q&A and 500 moderation attempts. Adjust them to your allowance before startup. Exceeding them can switch commentary to templates or make Q&A and chat unavailable. Both nodes share the counters. Production uses HYBRID with external Groq enabled. Viewer checks, over breaks and ball timing are unchanged. An open background socket still counts as a viewer.

## 3. Upload and start

Use the provided VM archive, or rebuild it from the repository root after source changes. The archive deliberately excludes credentials, local volumes and frontend files.

```powershell
tar -czf krikbuzz-vm.tar.gz backend/.dockerignore backend/pom.xml backend/src/main infra/production/Dockerfile infra/production/Caddyfile infra/production/compose.yaml infra/production/init.mjs infra/production/README.md
```

Replace the SSH destination and key file with your own. On a fresh VM run the following from PowerShell. For updates back up the database first and reuse the existing server environment.

```powershell
$vm = 'ubuntu@api.example.org'
$key = 'C:\path\to\your-ssh-key'
ssh -i $key $vm 'umask 077 && mkdir -p ~/krikbuzz/infra/production && chmod 700 ~/krikbuzz/infra/production'
scp -i $key ./krikbuzz-vm.tar.gz "${vm}:krikbuzz/"
scp -i $key ./infra/production/.env "${vm}:krikbuzz/infra/production/.env"
ssh -i $key $vm
```

In the VM's Linux shell run these commands. Compose reads the private file in the current directory. Build the shared image before starting both services.

```sh
cd ~/krikbuzz
tar -xzf krikbuzz-vm.tar.gz
cd infra/production
chmod 600 .env
docker compose config --quiet &&
docker compose build api-a &&
docker compose up -d --wait --wait-timeout 240
docker compose ps
```

Caddy obtains and renews certificates automatically when DNS and the public ports work. The two APIs and private data services should show healthy. Only the proxy publishes host ports. A fresh deployment starts with its own match data and accounts. Local accounts and push subscriptions are not migrated.

## 4. Verify the public deployment

```sh
curl -fsS https://api.example.org/api/health
curl -fsS https://krikbuzz.example.vercel.app/api/health
curl -s -o /dev/null -w '%{http_code}\n' https://api.example.org/api/ready
```

Both health requests should return `{"status":"ok"}` and readiness should return 404. On the production frontend confirm that the WebSocket upgrade returns 101, the score advances, the account survives a reload and sign-out clears the cookie. Check a prediction, moderated chat, a Groq answer and a real wicket alert on a subscribed device. A connected browser may incur Groq usage. Never share request headers or cookie values.

If REST works but the live indicator is missing, check the WSS hostname and the exact `FRONTEND_ORIGIN` in the VM file. After changing that file run `docker compose up -d --wait` again. For certificate failures check DNS, both firewalls and `docker compose logs --tail 50 proxy`. For a stale frontend close the old app tabs and reopen the production URL.

## Operations

Run `docker compose stop` to pause the stack and `docker compose up -d --wait` to resume. Services use `unless-stopped` and named volumes. Keep Docker enabled at boot. Do not remove the volumes. Keep encrypted, off-host MySQL backups and test restoration. Before an update choose a distinct `RELEASE_TAG` in the VM environment and retain the previous image for rollback. Rebuild api-a and roll the APIs one at a time only with compatible migrations. The two processes share a VM and do not protect against host failure.

The local Docker Desktop setup uses the root Compose file. The test-only `rehearsal.yaml` in the repository uses a separate Compose project, MOCK, local HTTPS and disposable data. Never apply it to a deployed stack.
