# Firebase Test Lab setup

The physical-device macrobenchmark runs automatically on every push to any branch and on manual workflow dispatch. Normal push runs use Firebase Test Lab, not Google Cloud Developer Device Platform.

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

## 3. Automatic physical-device benchmark

Every push triggers the Firebase Test Lab physical-device macrobenchmark after the validation job succeeds. The emulator instrumentation tests run separately. The release job waits for validation, emulator instrumentation, and the physical-device benchmark to succeed.

The current device target is a physical Pixel 6 (`oriole`, API 34). This Macrobenchmark measures cold startup and initial frame timing; it does not claim to measure every celebration effect.

## Cost and quota

Firebase Test Lab usage is subject to the project's plan and its physical-device quota. The workflow does not enable billing or upgrade the Firebase project automatically. If the available quota is exhausted, the physical benchmark can fail until quota becomes available again. Check the Firebase / Google Cloud usage and billing pages before relying on unattended runs.
