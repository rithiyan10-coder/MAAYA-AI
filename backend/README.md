# MAAYA Cloudflare AI backend

MAAYA uses Cloudflare Workers AI. No Gemini API key is required.

## Automatic deployment from GitHub

The repository includes `.github/workflows/deploy-cloudflare.yml`. After the two GitHub Actions secrets below are configured, every push that changes `backend/**` (and a manual workflow run) deploys this Worker from the `backend/` directory.

1. Sign in to the Cloudflare account that will own the Worker.
2. In the Cloudflare dashboard, open **Workers & Pages** and find the account ID in the account details.
3. Create an API token using the **Edit Cloudflare Workers** permission template. Keep the token private.
4. In GitHub, open this repository → **Settings → Secrets and variables → Actions → New repository secret**.
5. Add these two secrets:
   - `CLOUDFLARE_API_TOKEN` — the Cloudflare API token.
   - `CLOUDFLARE_ACCOUNT_ID` — the Cloudflare account ID.
6. Open **Actions → Deploy MAAYA Cloudflare backend → Run workflow**, or push a change under `backend/`.
7. Wait for the workflow to finish successfully. The Worker URL will be:
   `https://maaya-ai-api.<your-workers-subdomain>.workers.dev`

The Worker has the AI binding named `AI` configured in `wrangler.toml`. The chat endpoint is the Worker URL plus `/chat`.

## Connect the Android app

After deployment succeeds, set `MAAYA_API_URL` in `app/build.gradle.kts` to the exact deployed URL ending in `/chat`, then commit the change. Do not put the Cloudflare API token in the Android app or repository.

## Model and limits

The Worker currently calls `@cf/google/gemma-4-26b-a4b-it`. Workers AI usage is subject to the account's current model availability, usage allocation, and Cloudflare pricing. Check the Cloudflare dashboard for the account's actual limits.

## Privacy and security

Chat messages and the recent conversation context sent by the app are processed by Cloudflare Workers AI. Do not send passwords, verification codes, payment details, or other sensitive information. Never commit API tokens, passwords, or private keys.
