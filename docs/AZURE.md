# Krikbuzz Live on Azure · First deployment from Windows

**Goal** — one Ubuntu VM runs the backend. Your Windows laptop can be turned off after deployment. Vercel hosts the React frontend. No separate Azure database, Redis service, gateway or paid domain is needed.

## 1. Check your subscription before spending anything

1. Sign in at [portal.azure.com](https://portal.azure.com). Search for **Subscriptions** and open the active one. A Microsoft login by itself does not prove you have student credits.
2. If it says **Azure for Students**, check the remaining balance in **Education** or **Cost Management + Billing**. Keep spending protection enabled. If the plan is Starter, Pay-As-You-Go or the balance is unclear, pause before provisioning.
3. In **Virtual machines → Create → Azure virtual machine**, compare prices in an allowed region. Try Central India if available. If a region is blocked, check **Policy → Assignments** for the permitted regions.
4. Review VM, disk, public IPv4 and bandwidth costs using the portal and [Azure calculator](https://azure.microsoft.com/en-us/pricing/calculator/). Estimate your judging window using hourly cost × 24 × days, plus storage and networking. Leave a buffer. Avoid optional paid add-ons.

The [student offer](https://azure.microsoft.com/en-in/pricing/offers/ms-azr-0170p/) provides eligible students $100 over 12 months. If the credits run out the subscription can be disabled. An 8 GiB VM uses credit. The [free-hour sizes](https://azure.microsoft.com/en-in/free/students/) are too small for our full stack. The two Spring containers, MySQL and Redis have combined memory limits of 4.75 GiB before Caddy and Ubuntu. These are ceilings, not measured usage.

### Estimate before selecting Create

In the [Azure pricing calculator](https://azure.microsoft.com/en-us/pricing/calculator/), use USD and the same region as the VM. These example Central India rates come from the [Azure Retail Prices API](https://learn.microsoft.com/en-us/rest/api/cost-management/retail-prices/azure-retail-prices). Recheck them for your subscription and region. Only actual usage determines the final bill.

| Calculator item | Settings | Retail example for 730 hours |
|---|---|---:|
| Virtual Machines | 1 Linux Ubuntu B2as v2, regular priority, pay as you go, 730 h, no reservations | $0.0492/h × 730 = $35.92 |
| Managed Disks | 1 Standard SSD E6, 64 GiB, LRS. Count once if already included under VM storage. | $5.28 |
| IP Addresses | 1 regional Standard static public IPv4, 730 h | $0.005/h × 730 = $3.65 |
| Total before variable charges | Allow extra for disk operations, outbound bandwidth and any paid add-ons. | **$44.85** |

Pay as you go here is a calculator pricing option. Keep Azure for Students and its spending limit. At these rates the credit covers roughly 68 days of continuous use before extras or free allowances. For intermittent use, multiply $0.0492 by running hours and allow about $8.93 per full month for the disk and IP while retained. A 7-day run with the disk and IP retained for the whole month costs about $17.20 before extras. Check the portal estimate under **Size → See all sizes** and **Review + create**. It may show only compute. If a size is unavailable or the price differs, recalculate before creating resources.

## 2. Create the VM in Azure

Use a new resource group dedicated to this deployment. See [Microsoft's VM walkthrough](https://learn.microsoft.com/en-us/azure/virtual-machines/linux/quick-create-portal).

| Portal field | Selection |
|---|---|
| Subscription | Your verified student subscription |
| Resource group | Create new → `krikbuzz-rg` |
| Virtual machine name | `krikbuzz-api` |
| Region | A permitted region with a suitable size |
| Availability options | No infrastructure redundancy required |
| Image | Canonical Ubuntu Server 24.04 LTS, x64, Gen2, regular edition without Pro |
| Spot | Off, to avoid eviction during judging |
| Size | See all sizes → `Standard_B2as_v2` (2 vCPUs, 8 GiB). Another x64 option is `Standard_B2ms`. Compare estimates first. |
| Authentication | SSH public key |
| Username | `azureuser` |
| Key | Generate a new key pair → `krikbuzz-key` |
| Public inbound ports | None initially. Add the restricted rules below. |
| Disks | Standard SSD LRS, 64 GiB if available. No extra data disk for the initial demo. |
| Networking | New virtual network and subnet, new Standard static public IPv4, NIC network security group Basic, no load balancer, NAT gateway or Bastion |
| Management | Leave automatic shutdown off during judging. Check costs regularly. |

On **Review + create**, confirm subscription, region, size and cost. Only then select **Create → Download private key and create resource**. Keep `krikbuzz-key.pem` in Downloads or adjust the path in step 5. Keep a secure backup. Never upload this key to GitHub or share it.

**Checkpoint** — select **Go to resource**. The VM should say **Running** and have a public IPv4 address.

## 3. Allow only the required inbound connections

Open the VM → **Networking → Network settings**. Open the attached network security group (NSG) and select **Inbound security rules → Add**. Add three Allow rules. Use TCP, source ports `*`, destination Any, and unique priorities. Pick the next unused numbers if these are occupied.

| Priority | Name | Source | Destination port |
|---|---|---|---|
| 300 | ssh-home | My IP address, or your current public IPv4 followed by `/32` | 22 |
| 310 | web-http | Internet | 80 |
| 320 | web-https | Internet | 443 |

Check there is no broader custom SSH Allow rule. If you change Wi-Fi and SSH times out, update the SSH source IP. Keep 3306, 6379 and 8080 private. Caddy handles HTTP, HTTPS and secure WebSockets. Keep outbound internet access for image downloads, certificate issuance and Groq. See [Azure network security groups](https://learn.microsoft.com/en-us/azure/virtual-network/manage-network-security-group).

## 4. Get the API hostname and allowed browser origin

1. VM → **Overview** → click the **Public IP address** resource → **Configuration**. Enter a unique DNS name label, for example `krikbuzz-ak24`. Save. Copy the **full DNS name Azure displays**, including any extra suffix. [Azure DNS label guide](https://learn.microsoft.com/en-us/azure/virtual-machines/create-fqdn).
2. Copy the existing **production** frontend origin, for example `https://your-project.vercel.app`. Use HTTPS with no path or trailing slash. This sets the backend browser allowlist. Leave frontend code, hosting and settings unchanged. If the site has no hostname yet, use `https://pending.invalid` for direct backend checks only. Once you have the real origin, update `FRONTEND_ORIGIN` and `VAPID_SUBJECT` in the private production file on both machines, then run `sudo docker compose up -d --wait` from the VM production directory. Keep existing keys.

## 5. Connect from Windows PowerShell

Replace the two sample hostnames below. Use the real Azure DNS name, not the example. Keep this PowerShell window open so the variables survive.

```powershell
Set-Location D:\Krikbuzz-Live
$apiName = 'replace-with-azure-dns-name'
$site = 'https://replace-with-production-project.vercel.app'
$key = "$HOME\Downloads\krikbuzz-key.pem"
$vm = "azureuser@$apiName"
Test-Path $key
Resolve-DnsName $apiName -Type A
Test-NetConnection $apiName -Port 22
```

Expect `True`, the public IP shown in Azure, and `TcpTestSucceeded : True`. If any check fails, correct the key path, DNS or SSH rule first.

To verify the first SSH connection, use Azure VM → **Run command → RunShellScript** and run `for f in /etc/ssh/ssh_host_*_key.pub; do ssh-keygen -lf "$f"; done`. Compare the relevant SHA256 host fingerprint to the one SSH displays. [Azure Run Command](https://learn.microsoft.com/en-us/azure/virtual-machines/linux/run-command).

```powershell
ssh.exe -i $key $vm
```

Type `yes` only if the fingerprints match. After login the prompt should begin with `azureuser@`. You are now inside Ubuntu.

## 6. Install Docker on the Ubuntu VM

Use this on a fresh Ubuntu 24.04 VM. Run the whole block in the SSH terminal. The repository and packages follow [Docker's official Ubuntu instructions](https://docs.docker.com/engine/install/ubuntu/).

```bash
sudo cloud-init status --wait
sudo apt-get update
sudo apt-get install -y ca-certificates curl
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
sudo tee /etc/apt/sources.list.d/docker.sources >/dev/null <<EOF
Types: deb
URIs: https://download.docker.com/linux/ubuntu
Suites: noble
Components: stable
Architectures: $(dpkg --print-architecture)
Signed-By: /etc/apt/keyrings/docker.asc
EOF
sudo apt-get update
sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo docker version
sudo docker compose version
umask 077
mkdir -p ~/krikbuzz/infra/production
chmod 700 ~/krikbuzz/infra/production
exit
```

Check that Docker reports both a client and server and Compose reports a version. After `exit` you should be back in PowerShell.

## 7. Generate secrets and upload the package from Windows

These commands are for the **first deployment only**. The generator reads your three local Groq keys and creates a new, separate environment for the server. It refuses to overwrite an existing production file. Keep it private and backed up. Do not upload the root `.env`, your SSH private key or a folder containing them.

```powershell
Set-Location D:\Krikbuzz-Live
node infra/production/init.mjs $apiName $site --use-local-groq
```

If generation fails, stop and resolve the error. If the production file already exists, check its `API_HOST` and `FRONTEND_ORIGIN` privately and reuse the existing credentials. Review the production Groq daily attempt budgets of 500 commentary, 250 Q&A and 500 moderation. The 25 reserved summaries are included in the commentary budget. Live Groq usage is separate from Azure credits.

```powershell
scp.exe -i $key .\krikbuzz-vm.tar.gz "$($vm):krikbuzz/"
scp.exe -i $key .\infra\production\.env "$($vm):krikbuzz/infra/production/.env"
ssh.exe -i $key $vm
```

Both transfers should reach 100%. The second SSH login returns you to Ubuntu.

## 8. Start the backend on Ubuntu

```bash
cd ~/krikbuzz
tar -xzf krikbuzz-vm.tar.gz
cd infra/production
chmod 600 .env
sudo docker compose config --quiet &&
sudo docker compose build api-a &&
sudo docker compose up -d --wait --wait-timeout 300
sudo docker compose ps
```

The initial build downloads Java, Maven dependencies and container images. Wait for completion. Expect `mysql`, `redis`, `api-a` and `api-b` healthy, and `proxy` running. Both APIs use the same built image. The database starts empty and Flyway initializes it. The deployment is independent of your local users and match history. [Caddy](https://caddyserver.com/docs/automatic-https) obtains HTTPS certificates automatically when DNS and ports 80 and 443 work.

If startup fails, inspect only the relevant logs locally.

```bash
sudo docker compose logs --tail 50 proxy
sudo docker compose logs --tail 50 api-a api-b
df -h /
free -h
```

Never paste credentials or full expanded Compose configuration. After verifying the services, run `exit`. Docker keeps running on Azure after SSH disconnects.

## 9. Verify from Windows

```powershell
curl.exe -fsS "https://$apiName/api/health"
curl.exe -s -o NUL -w "%{http_code}" "https://$apiName/api/ready"
$score = "https://$apiName/api/matches/demo/scorecard"
$before = (Invoke-RestMethod $score).asOfSeq
Start-Sleep -Seconds 25
$after = (Invoke-RestMethod $score).asOfSeq
"Delivery sequence $before to $after"
```

- The public health request should return `{"status":"ok"}`. Readiness should return 404. The second delivery sequence should be higher during active play. Retry after an innings break if needed. If TLS fails, inspect public DNS, the two web rules and Caddy logs.

### Optional integration checks for a frontend already pointing to this host

Skip these when verifying the Azure backend alone. Setting the backend allowlist does not redirect a deployed website. See the [separate integration notes](../infra/production/README.md) for a future frontend rollout.

- Run `curl.exe -fsS "$site/api/health"` to check the existing Vercel proxy.
- Open the Vercel site in a regular browser window. Confirm the score updates without refreshing. In developer tools → Network → WS, look for a `101` upgrade on the Azure host.
- Create a new fan, refresh and verify sign-in persists. Submit a prediction, send a chat message, ask one match question and check sign-out. Enable notifications on the new frontend origin to test a real wicket. These actions may use Groq credits.
- If only WebSockets fail, recheck `FRONTEND_ORIGIN` in the VM file, then run `sudo docker compose up -d --wait` in `~/krikbuzz/infra/production`.

## 10. Keep costs under control

Open **Cost Management → Cost analysis** with the student subscription selected and filter by resource group `krikbuzz-rg`. Check **Education** for credit remaining. Usage data can lag. Configure a budget alert under **Cost Management → Budgets** if available. Alerts alone do not shut down the VM.

Keep the VM running during judging. Monitor the remaining student balance, free disk space and database backups. The simulator keeps writing even with no viewers. Back up MySQL and the production environment securely before changing the VM or upgrading the deployment.

When you no longer need the demo online, click **Stop** in the Azure portal and confirm **Stopped (deallocated)**. Stopping Docker alone does not stop VM charges. Storage and public IP resources can continue to incur costs. Do not delete the VM, resource group or volumes without a verified backup. See [Azure VM billing states](https://learn.microsoft.com/en-us/azure/virtual-machines/states-billing).
