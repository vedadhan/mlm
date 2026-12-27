# Deploy to Google Cloud

The website runs on **Firebase Hosting**, the backend on **Cloud Run**, the database on **Cloud SQL**, and uploaded files in a
private **Cloud Storage** bucket. No Dockerfile is needed. Everything is in Mumbai (`asia-south1`).

```
Visitor ──► Firebase Hosting ── website files
                   └── /api/** ──► Cloud Run (Spring Boot) ──► Cloud SQL (private address)
                                          │                └─► Cloud Storage bucket (KYC, receipts, photos)
Cloud Scheduler ── two jobs ──────────────┘
```

**Costs.** Cloud SQL runs, and is charged, all day; it will be the largest item. Cloud Run, storage, the two scheduler jobs and Hosting
have free allowances. Check the [pricing calculator](https://cloud.google.com/products/calculator) and set a budget alert under
**Billing → Budgets** before you start.

## Before you start

- A Google Cloud project with billing switched on, and the Owner role in it.
- The code pushed to GitHub, including `frontend/firebase.json` and `backend/ayuvexa-backend/.gcloudignore`.
- **Use [Cloud Shell](https://shell.cloud.google.com)** for every command below. It is a Linux terminal in the browser with `gcloud`,
  `git` and Node already installed. The commands are not written for PowerShell, where a secret would also get an unwanted line break at its end.

## 1. Settings used by all commands

Cloud Shell forgets variables when it closes, so keep them in a file. Change the first two lines.

```bash
cat > ~/ayuvexa.env <<'EOF'
export PROJECT_ID=your-project-id
export BUCKET=your-project-id-private-files
export REGION=asia-south1
export DB_INSTANCE=ayuvexa-db
export BACKEND_SA=ayuvexa-backend@$PROJECT_ID.iam.gserviceaccount.com
export JOBS_SA=ayuvexa-jobs@$PROJECT_ID.iam.gserviceaccount.com
gcloud config set project $PROJECT_ID
export PROJECT_NUMBER=$(gcloud projects describe $PROJECT_ID --format='value(projectNumber)')
export API_URL=https://ayuvexa-backend-$PROJECT_NUMBER.$REGION.run.app
EOF
source ~/ayuvexa.env
```

**Run `source ~/ayuvexa.env` again whenever you open a new Cloud Shell.** There is nothing secret in the file.

Get the code, and switch on the services:

```bash
git clone https://github.com/vedadhan/mlm.git ~/mlm

gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com \
  sqladmin.googleapis.com secretmanager.googleapis.com cloudscheduler.googleapis.com \
  servicenetworking.googleapis.com compute.googleapis.com storage.googleapis.com firebasehosting.googleapis.com
```

## 2. Accounts and rights

One account for the backend, one for the scheduled jobs, and the right to build for Google's default build account:

```bash
gcloud iam service-accounts create ayuvexa-backend --display-name="Ayuvexa backend"
gcloud iam service-accounts create ayuvexa-jobs --display-name="Ayuvexa scheduled jobs"

gcloud projects add-iam-policy-binding $PROJECT_ID --condition=None \
  --member=serviceAccount:$PROJECT_NUMBER-compute@developer.gserviceaccount.com --role=roles/run.builder
```

## 3. Database

The database gets only a private address, so it cannot be reached from the internet. First connect the project's network to Cloud SQL (once):

```bash
gcloud compute addresses create google-managed-services-default --global \
  --purpose=VPC_PEERING --prefix-length=16 --network=default
gcloud services vpc-peerings connect --service=servicenetworking.googleapis.com \
  --ranges=google-managed-services-default --network=default
```

Create the database server. This takes about ten minutes.

```bash
gcloud sql instances create $DB_INSTANCE --database-version=POSTGRES_16 --edition=enterprise --tier=db-g1-small \
  --region=$REGION --network=default --no-assign-ip --storage-size=10 --storage-auto-increase \
  --backup-start-time=20:30 --enable-point-in-time-recovery --deletion-protection
```

- `db-g1-small` is a small shared machine, fine for testing and a quiet start, but Google gives no uptime guarantee for it.
  Change it later with `gcloud sql instances patch $DB_INSTANCE --tier=...`; it restarts for a moment.
- Backups run every day at 02:00 Indian time (20:30 UTC).

Create the database and the application's user, and put the password straight into Secret Manager:

```bash
gcloud sql databases create mlm --instance=$DB_INSTANCE
DB_PASSWORD=$(openssl rand -hex 24)
gcloud sql users create mlm_app --instance=$DB_INSTANCE --password=$DB_PASSWORD
printf '%s' "$DB_PASSWORD" | gcloud secrets create DB_PASSWORD --data-file=-
unset DB_PASSWORD
```

**Do not create any tables.** The backend creates them at its first start.

## 4. Secret keys

```bash
openssl rand -base64 48 | tr -d '\n' | gcloud secrets create JWT_SECRET --data-file=-
openssl rand -base64 32 | tr -d '\n' | gcloud secrets create DATA_ENCRYPTION_KEY --data-file=-

read -rsp "Password for the first administrator (at least 8 characters): " P; echo
printf '%s' "$P" | gcloud secrets create ADMIN_PASSWORD --data-file=-; unset P

for s in DB_PASSWORD JWT_SECRET DATA_ENCRYPTION_KEY ADMIN_PASSWORD; do
  gcloud secrets add-iam-policy-binding $s --member=serviceAccount:$BACKEND_SA --role=roles/secretmanager.secretAccessor
done
```

> **Back up `DATA_ENCRYPTION_KEY`** in a password manager. Show it with
> `gcloud secrets versions access 1 --secret=DATA_ENCRYPTION_KEY`. Without it, saved PAN and bank account numbers can never be read again.
> Never change it once real members exist.

## 5. Bucket for uploaded files

```bash
gcloud storage buckets create gs://$BUCKET --location=$REGION --uniform-bucket-level-access --public-access-prevention
gcloud storage buckets add-iam-policy-binding gs://$BUCKET --member=serviceAccount:$BACKEND_SA --role=roles/storage.objectUser
```

Never make it public. Product pictures are in it too, but the backend serves them.

## 6. Backend

```bash
cd ~/mlm/backend/ayuvexa-backend
DB_IP=$(gcloud sql instances describe $DB_INSTANCE --format='value(ipAddresses[0].ipAddress)')

gcloud run deploy ayuvexa-backend --source . --region=$REGION --allow-unauthenticated \
  --set-build-env-vars=GOOGLE_RUNTIME_VERSION=17 \
  --service-account=$BACKEND_SA --execution-environment=gen2 \
  --memory=1Gi --cpu=1 --max-instances=3 --timeout=900 \
  --network=default --subnet=default --vpc-egress=private-ranges-only \
  --add-volume="mount-path=/mnt/files,type=cloud-storage,bucket=$BUCKET,readonly=false,mount-options=file-mode=666;dir-mode=777" \
  --update-env-vars="DB_URL=jdbc:postgresql://$DB_IP:5432/mlm?sslmode=require,DB_USERNAME=mlm_app,FILES_DIR=/mnt/files,ADMIN_USERNAME=AYUADMIN,JOBS_TRIGGER=http,JOBS_OIDC_AUDIENCE=$API_URL,JOBS_SERVICE_ACCOUNT=$JOBS_SA" \
  --update-secrets="DB_PASSWORD=DB_PASSWORD:1,JWT_SECRET=JWT_SECRET:1,DATA_ENCRYPTION_KEY=DATA_ENCRYPTION_KEY:1,ADMIN_PASSWORD=ADMIN_PASSWORD:1"
```

- `--allow-unauthenticated` lets the website reach the API. The application itself checks every sign-in and permission.
- `mount-options` lets the application write to the folder, whichever user Google runs it as. Only the application is in that container.
- `--max-instances=3` with 5 database connections each stays inside what the small database allows.
- **Never set `SPRING_PROFILES_ACTIVE=local`.** The application refuses to start with it on Cloud Run.

Check it. Both must answer with JSON:

```bash
curl $API_URL/api/health; echo
curl -s $API_URL/api/config | head -c 200; echo
```

If it does not start, read the reason:

```bash
gcloud run services logs read ayuvexa-backend --region=$REGION --limit=100
```

| Message in the log | Reason |
| --- | --- |
| `Could not resolve placeholder 'X'` | The variable or secret `X` is missing |
| `Connection timed out` to the database | The network settings of step 3 or 6 are missing |
| `password authentication failed` | `DB_USERNAME`, or the secret has a line break at its end |
| The volume cannot be mounted | Bucket name, or the role of step 5 |

## 7. Scheduled jobs

They cancel unpaid orders, send refunds and calculate the weekly and monthly bonuses. **Without them no bonus is paid.**
Two of Google's three free jobs are used.

```bash
gcloud scheduler jobs create http ayuvexa-payments --location=$REGION --schedule="*/5 * * * *" --time-zone=Asia/Kolkata \
  --uri=$API_URL/api/internal/jobs/payments --http-method=POST --attempt-deadline=300s \
  --oidc-service-account-email=$JOBS_SA --oidc-token-audience=$API_URL

gcloud scheduler jobs create http ayuvexa-nightly --location=$REGION --schedule="30 0 * * *" --time-zone=Asia/Kolkata \
  --uri=$API_URL/api/internal/jobs/nightly --http-method=POST --attempt-deadline=900s \
  --oidc-service-account-email=$JOBS_SA --oidc-token-audience=$API_URL

gcloud scheduler jobs run ayuvexa-payments --location=$REGION
```

After a minute, **Cloud Scheduler** in the console must show **Success** for `ayuvexa-payments`. If it failed with `401`, `JOBS_OIDC_AUDIENCE` or
`JOBS_SERVICE_ACCOUNT` of the backend differs from the job.

## 8. Website

Connect the project to Firebase once. This asks you to sign in, and moves the project to the pay-as-you-go plan (Blaze), which Hosting needs to reach Cloud Run.

```bash
npm install -g firebase-tools
firebase login --no-localhost
firebase projects:addfirebase $PROJECT_ID
```

Build and publish. Node 22 or newer is needed; if `node -v` shows less, run `nvm install 22` first.

```bash
cd ~/mlm/frontend
npm ci --ignore-scripts
npm run build
firebase deploy --only hosting --project $PROJECT_ID
```

The website is now at `https://PROJECT_ID.web.app`. For your own domain, open **Firebase console → Hosting → Add custom domain** and follow
the steps. The HTTPS certificate is free.

`firebase.json` holds the name `ayuvexa-backend` and the region. If you change either in step 6, change it there too.

## 9. Test before telling anyone

1. Sign in at `/admin/login` as `AYUADMIN`. `ADMIN` / `12345` must be **refused**.
2. Add a member. Sign in as that member in a private window, and change the temporary password.
3. **Upload a KYC file,** open it as the administrator, and approve it. Then check that it is in the bucket: `gcloud storage ls gs://$BUCKET/kyc/`.
4. Reload a page such as `/products` in the browser. It must not show "not found".
5. **Check that one visitor cannot block the others.** Firebase passes on each visitor's address in the header `Fastly-Client-IP`, but does not
   document it. From Cloud Shell, use up the limit of one visitor. The last lines must show `429`:

   ```bash
   for i in $(seq 35); do curl -s -o /dev/null -w "%{http_code} " https://PROJECT_ID.web.app/api/members/AYU000000/lookup; done; echo
   ```

   **Within the same minute,** open `https://PROJECT_ID.web.app/api/members/AYU000000/lookup` on a phone with mobile data. It must say "not found".
   If it says "Too many attempts", the header is missing and all visitors share one limit. Raise it then; the lock after five wrong
   passwords still protects each account:

   ```bash
   gcloud run services update ayuvexa-backend --region=$REGION --update-env-vars=APP_SECURITY_PUBLICREQUESTSPERMINUTE=600
   ```

6. Remove the first administrator's password from the settings. It is not needed any more:

   ```bash
   gcloud run services update ayuvexa-backend --region=$REGION --remove-secrets=ADMIN_PASSWORD
   gcloud secrets delete ADMIN_PASSWORD
   ```

## 10. Before the first real sale

- **Company details for invoices.** The `^|^` allows commas in the address:

  ```bash
  gcloud run services update ayuvexa-backend --region=$REGION \
    --update-env-vars="^|^COMPANY_GSTIN=YOUR_GSTIN|COMPANY_ADDRESS=Street, City, PIN|COMPANY_STATE=Uttar Pradesh"
  ```

- **Razorpay,** once it has approved the business: see [Online payments](#online-payments-razorpay) below. Until then members can pay only from their wallet.
- **The plan.** Set the approved percentages and caps, then switch `plan.confirmed` on. Until then no matching, direct referral or monthly bonus is paid.
  There is no screen for this yet; see [the backend README](backend/ayuvexa-backend/README.md#before-the-first-live-order).
- Company bank accounts, products, and the phone number and address in `frontend/src/config/company.js`.

## Online payments (Razorpay)

No code changes are needed. Get Razorpay's **written approval** for the business first: gateways often restrict MLM companies.

**1. Try it on your own computer with test keys.** Start the backend with the three `RAZORPAY_...` values of Razorpay's test mode and
`APP_RAZORPAY_MOCK=false`; without the last one it does not start, because the `local` profile uses made-up payments. Razorpay cannot reach
your computer, so this does not test the webhook.

**2. Store the live keys.** The key ID and key secret come from the Razorpay dashboard; the secret is shown only once. The webhook secret is
a long random password that you choose. Each value is asked for without being shown:

```bash
source ~/ayuvexa.env
for s in RAZORPAY_KEY_ID RAZORPAY_KEY_SECRET RAZORPAY_WEBHOOK_SECRET; do
  read -rsp "$s: " V; echo
  printf '%s' "$V" | gcloud secrets create $s --data-file=-; unset V
  gcloud secrets add-iam-policy-binding $s --member=serviceAccount:$BACKEND_SA --role=roles/secretmanager.secretAccessor
done

gcloud run services update ayuvexa-backend --region=$REGION \
  --update-secrets="RAZORPAY_KEY_ID=RAZORPAY_KEY_ID:1,RAZORPAY_KEY_SECRET=RAZORPAY_KEY_SECRET:1,RAZORPAY_WEBHOOK_SECRET=RAZORPAY_WEBHOOK_SECRET:1"
```

- Set all three together. With only one or two the backend does not start.
- **Never set `RAZORPAY_MOCK=true`:** orders would be confirmed without any money.
- To change a key later, add a version with `gcloud secrets versions add NAME --data-file=-`, then run the last command with the new version number.

**3. Add the webhook** in the Razorpay dashboard, in live mode. It confirms an order even if the customer closes the browser after paying.

| Field | Value |
| --- | --- |
| URL | `https://YOUR_DOMAIN/api/payments/webhook` |
| Secret | The same value as `RAZORPAY_WEBHOOK_SECRET` |
| Events | `payment.captured`, `payment.failed`, `order.paid`, `refund.processed`, `refund.failed` |

After `refund.failed` the backend only writes an error to its log. Make that refund by hand in the Razorpay dashboard.

**4. Check it with real money.** The job `ayuvexa-payments` of step 7 must be running: it cancels unpaid orders and sends waiting refunds.
Place one small order, check that it is confirmed, then cancel it and check the refund. The dashboard must show the webhook as delivered.

## Updating later

```bash
source ~/ayuvexa.env && cd ~/mlm && git pull

# Backend: keeps all settings. New database scripts run by themselves.
cd ~/mlm/backend/ayuvexa-backend && gcloud run deploy ayuvexa-backend --source . --region=$REGION

# Website
cd ~/mlm/frontend && npm ci --ignore-scripts && npm run build && firebase deploy --only hosting --project $PROJECT_ID
```

Publish the backend first when both change.

**To go back:**

- **Website:** Firebase console → Hosting → the older release → **Roll back**.
- **Backend:** `gcloud run revisions list --service=ayuvexa-backend --region=$REGION`, then
  `gcloud run services update-traffic ayuvexa-backend --region=$REGION --to-revisions=REVISION=100`.
  Afterwards new versions stay switched off until you run the same command with `--to-latest`.
- **Database changes are not undone** by going back. Take a backup before a release that contains a new `V` script:
  `gcloud sql backups create --instance=$DB_INSTANCE`.

## If it is slow

Cloud Run stops the backend when nobody uses it, and Spring Boot needs a while to start again. The job that runs every five minutes usually
keeps it awake. If the first page is still slow, keep one instance running (this costs more):

```bash
gcloud run services update ayuvexa-backend --region=$REGION --min-instances=1
```
