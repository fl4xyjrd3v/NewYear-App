# Firebase Test Lab setup

The physical-device macrobenchmark is manual-only so normal pushes do not consume the Firebase Test Lab daily quota.

## 1. Create the Firebase project

1. Open https://console.firebase.google.com/ and create a project.
2. Keep the project on the Spark (no-cost) plan to start.
3. In Google Cloud Console, select the same project and enable the Firebase Test Lab API.
4. Create a service account for GitHub Actions. Grant it the Firebase Test Lab testing role (`roles/cloudtestservice.testAdmin`). Grant the minimum additional Cloud Storage permission required if the project uses a custom results bucket.

## 2. Add GitHub Actions secrets

In the repository, open **Settings → Secrets and variables → Actions → New repository secret** and add:

- `FIREBASE_PROJECT_ID`: the Firebase / Google Cloud project ID.
- `FIREBASE_SERVICE_ACCOUNT`: the complete JSON key for the service account.

Never commit the service-account JSON or paste it into source files. Keep the existing Android signing secrets separate.

## 3. Run a physical-device benchmark

1. Open **Actions → Validate and Publish Android Release**.
2. Select **Run workflow** on the `main` branch.
3. Check **Run the Firebase Test Lab physical-device benchmark**.
4. Start the workflow and inspect the `physical-benchmark` job and its Firebase Test Lab result link.

The current device target is a physical Pixel 6 (`oriole`, API 34). This Macrobenchmark measures cold startup and initial frame timing; it does not claim to measure every celebration effect. The job is deliberately opt-in because physical-device usage is quota-limited.

## Cost control

Start on Spark and leave the physical benchmark checkbox off for ordinary commits. The workflow does not enable billing or upgrade the Firebase project. If the free physical-device quota is exhausted, wait for the quota reset rather than switching to Blaze automatically.
