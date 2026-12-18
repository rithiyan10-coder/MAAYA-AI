# MAAYA Cloudflare AI backend

The deployed Worker is `maaya-ai-api` at:

`https://maaya-ai-api.maaya-ai.workers.dev`

- Health: `GET /health`
- Chat: `POST /chat` with JSON `{"message":"...","history":[]}`
- Workers AI binding: `AI`
- Model: `@cf/meta/llama-3.1-8b-instruct`

The Worker is deployed and its AI binding is configured. The model was separately verified through the Cloudflare Workers AI API. The Worker itself still needs an end-to-end HTTP chat test from the Android device.

## GitHub automatic deployment
The workflow in `.github/workflows/deploy-cloudflare.yml` requires repository Actions secrets:
- `CLOUDFLARE_API_TOKEN`: token with Workers Scripts write permission.
- `CLOUDFLARE_ACCOUNT_ID`: Cloudflare account ID.

Add these under GitHub repository Settings → Secrets and variables → Actions. Never commit tokens or put them in Android app source.

## Privacy
Chat prompts and recent conversation history are sent to Cloudflare Workers AI. Do not send passwords, verification codes, payment details, or highly sensitive information.
