# STORYVERSE callable AI backend

The Android client calls `storyverseAssistant` in `asia-southeast1`. The function
requires Firebase Authentication, accepts a bounded conversation history, reads
published catalog records (including the coursework demo catalog), applies
per-user hourly limits, and keeps the Gemini key in Firebase Secret Manager.
Demo records are passed with provenance flags so the model can state that their
fictional stories and chapter content are coursework examples. A small local
catalog lookup is available in the Android client when Functions is not ready;
it is explicitly labeled as retrieval, not generative AI.

The function is intentionally not deployed from this workspace. Deployment may
enable billable Cloud Functions, Cloud Build, Artifact Registry, Secret Manager,
and Gemini API usage. Before deployment, an authorized project owner must:

1. Confirm billing and enable the required Google Cloud APIs for Functions v2.
2. Configure the secret with `firebase functions:secrets:set GEMINI_API_KEY`.
3. Configure Firestore TTL for `_storyverseAssistantRateLimits.expiresAt` if
   automatic cleanup is desired; expired records do not grant additional quota.
4. Deploy the configured local Functions source with `firebase deploy --only functions`.
5. Verify the chapter publication field and Firestore Rules against real,
   non-mock catalog records before enabling chapter-grounded answers.

The current Firebase project read returned 360 published records marked
`STORYVERSE_MOCK_360`; their descriptions and chapters are synthetic demo data.
The Android app preserves the provenance markers and uses that catalog as the
primary coursework demonstration source. No API key, provider credential,
deployment, or billable cloud resource is included here.
