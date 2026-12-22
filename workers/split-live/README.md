# LedgeKit Live Split Sync — Cloudflare Worker Setup (Free Tier)

This 1-file Cloudflare Worker gives your shared Split Bill links **live auto-updating** while keeping trip data **end-to-end encrypted (AES-256-GCM)**. The decryption key stays inside the `#k=...` URL fragment and is never sent to Cloudflare.

## 3-Step Deploy (~3 minutes)

1. Install Wrangler and log in:
   ```bash
   npm install -g wrangler
   wrangler login
   ```
2. Create the free KV namespace and paste its `id` into `wrangler.toml`:
   ```bash
   cd workers/split-live
   wrangler kv namespace create SPLIT_KV
   ```
3. Deploy the Worker:
   ```bash
   wrangler deploy
   ```
   Copy your deployed URL (e.g. `https://ledgekit-split-live.<your-subdomain>.workers.dev`) and paste it once into **LedgeKit → Split Bills → Share → Live Sync Worker URL**.

After that, tap **Publish / Copy Live Link** on any split group. Every expense edit, deletion, or settlement in LedgeKit automatically updates the exact same link in the background!
