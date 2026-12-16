# MAAYA free AI backend

This backend uses Cloudflare Workers AI. It does not need a Gemini API key.

## Deploy
1. Create a Cloudflare account and a Worker project.
2. Add the files from this folder to the Worker project.
3. Keep the AI binding named AI (configured in wrangler.toml).
4. Deploy the Worker. Its URL will look like https://maaya-ai-api.<your-subdomain>.workers.dev.
5. Add /chat to the URL and place it in app/build.gradle.kts as MAAYA_API_URL.
6. Push the change to GitHub to trigger the Android APK workflow.

Cloudflare Workers AI currently includes a limited free daily allocation (10,000 Neurons/day on Workers Free). Requests stop when the free allocation or model capacity/limits are reached. Check the current dashboard and pricing before deployment.

Never put passwords, API tokens, or private keys in this repository or in the Android app.