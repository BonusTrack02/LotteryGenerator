# Google Play deployment

The `Google Play CD` workflow uses the tag suffix to select the deployment.

- `*-beta` builds, signs, and publishes an app bundle to open testing (`beta`).
- `X.Y.Z+CODE-prod` promotes the specified open testing bundle to production.
  For example, `2.12.2+22-prod` selects version code `22` and sets the Play
  Console release name to `2.12.2 (22)`, even if a newer beta exists.

## Manual deployments

In the Actions tab, choose **Google Play CD** and **Run workflow**. Select the
branch containing the workflow configuration you intend to run.

| Target | `version_code` | `version_name` | Action |
| --- | --- | --- | --- |
| `internal` | Empty | Empty | Build and upload a new internal testing bundle. |
| `beta` | Empty | Empty | Build and upload a new open testing bundle. |
| `beta` | Internal bundle code | Matching version name | Promote from internal to open testing. |
| `production` | Open testing bundle code | Matching version name | Promote from open testing to production. |

For a promotion, copy both values from the intended bundle in Play Console.
For example, enter `22` and `2.12.2` to set the release name to `2.12.2 (22)`.
The code selects the existing bundle. The name labels the release in Play
Console. The workflow checks the input formats, so verify that the two values
belong to the same bundle before running it.

Promotions require a positive integer code and a version name in `X.Y.Z`
format. The combined release name must fit within 50 characters. Supplying
only one value stops the workflow before it can upload or promote a bundle.

## GitHub environment

Create environments named `google-play-internal` and
`google-play-production`. Add protection rules if a manual approval should be
required before a deployment, especially for production. The existing
`google-play-internal` environment supplies credentials for both internal and
open testing; its name is retained so existing secrets and WIF bindings work.

## Google Cloud authentication

The workflow uses GitHub OIDC and Google Cloud Workload Identity Federation to
obtain short-lived credentials. It does not use a service account JSON key.

Add these repository or environment variables under Actions variables:

| Variable | Value |
| --- | --- |
| `GCP_WORKLOAD_IDENTITY_PROVIDER` | Full provider resource name, such as `projects/123456789012/locations/global/workloadIdentityPools/github-actions/providers/lottery-generator` |
| `GCP_SERVICE_ACCOUNT` | Play publishing service account email |

The Workload Identity Provider must trust this repository, and its principal
must have `roles/iam.workloadIdentityUser` on the service account. Invite the
same service account in Google Play Console and grant app-level permissions to
release to testing tracks and production.

New test deployments build the signed bundle before authenticating. GitHub
OIDC credentials are short-lived, so authentication is intentionally performed
immediately before the Play API upload. Open testing promotions prepare the
Gradle task before authenticating and do not rebuild the bundle.

## Required secrets

Add these secrets to the `google-play-internal` environment or the repository:

| Secret | Value |
| --- | --- |
| `GOOGLE_SERVICES_JSON_BASE64` | Base64-encoded production `app/google-services.json` |
| `UPLOAD_KEYSTORE_BASE64` | Base64-encoded Play upload keystore |
| `UPLOAD_STORE_PASSWORD` | Upload keystore password |
| `UPLOAD_KEY_ALIAS` | Upload key alias |
| `UPLOAD_KEY_PASSWORD` | Upload key password |
| `ADMOB_APPLICATION_ID` | Production AdMob application ID |
| `ADMOB_BANNER_AD_ID` | Production banner ad unit ID |
| `ADMOB_NATIVE_AD_ID` | Production native ad unit ID |
| `ADMOB_WEBVIEW_BANNER_AD_ID` | Production WebView banner ad unit ID |
| `ADMOB_APP_OPEN_AD_ID` | Production app-open ad unit ID |

The production environment does not need the build and signing secrets because
it promotes an existing open testing release. It still resolves the two Google
Cloud variables listed above and can retain approval protection rules.

Encode files as single-line base64 values on macOS:

```bash
base64 -i app/google-services.json | tr -d '\n'
base64 -i /path/to/upload-keystore.jks | tr -d '\n'
```

Store the resulting values directly in the corresponding GitHub secrets. Never
commit the decoded files or generated Google Cloud credentials to the
repository.

## Release flow

1. Confirm and update `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Prepare a release branch from the verified `develop` commit.
3. Push a beta tag containing the app version and `versionCode`, for example
   `2.12.0+20-beta`. The workflow uploads versionCode 20 to open testing.
4. After testing and completing the release into `main`, push
   `2.12.0+20-prod`. The workflow promotes version code `20` to production
   with the release name `2.12.0 (20)`.

Every new bundle upload must use a `versionCode` that has not been uploaded before.
Use the same version name and code in the production tag as in the beta tag.
Promotion reuses the tested bundle without rebuilding or uploading it again.
