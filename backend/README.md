# CommentX AI backend (FastAPI)

Holds your OpenAI key, checks the app's access key, rate-limits, builds the prompts and returns exactly the JSON the Android app expects (`../docs/BACKEND_CONTRACT.md`).

| Endpoint | Auth | Purpose |
|---|---|---|
| `GET /health` | none | uptime check |
| `POST /api/v1/generate-comments` | Bearer | 5 comments (one per style) + post analysis |
| `POST /api/v1/regenerate-comment` | Bearer | regenerate / shorten / expand / change tone for one comment |

## Run locally

```bash
cd backend
python -m venv .venv && source .venv/bin/activate      # Windows: .venv\Scripts\activate
pip install -r requirements.txt -r requirements-dev.txt
cp .env.example .env                                   # then edit it (see below)
python -c "import secrets; print(secrets.token_urlsafe(32))"   # use as your access-key secret
uvicorn app.main:build --factory --reload --port 8000
pytest                                                 # 19 tests, no OpenAI key needed
```

`.env` needs two things: `OPENAI_API_KEY` and `API_KEYS=me:<your-long-secret>`. The server refuses to start without them.

In the app: **Settings → AI backend** → Backend URL (`http://10.0.2.2:8000/` on the Android emulator) and Access key = the secret after `me:`.

## Deploy (needs HTTPS for a real phone)

Any host that runs a Dockerfile works. Example on Render:

1. New → **Web Service** → connect the GitHub repo → **Root Directory:** `backend` → Runtime: **Docker**.
2. Environment variables: `OPENAI_API_KEY`, `API_KEYS` (and optionally the others from `.env.example`).
3. Deploy. Your URL looks like `https://commentx-xxxx.onrender.com/`. Put it in the app's Settings, or set the `COMMENTX_BASE_URL` Actions variable before building the APK.

Free tiers sleep when idle, so the first request after a pause can take about a minute.

To give someone access, add another `label:secret` to `API_KEYS`; to revoke, remove it. Keep to one worker (limits are per process); use Redis if you scale out.

## What it enforces

- **Auth:** constant-time check of the Bearer key against every configured key; no keys configured means no startup.
- **Limits:** per key, 10/min and 200/day by default; 429 with `Retry-After`. Post ≤3000 chars, body ≤32 KB, output ≤900 tokens, upstream timeout 30 s (one retry).
- **Prompt safety:** guardrails are server-side only (client `rules` are ignored); the post is passed as delimited untrusted data; the model may not invent experience that isn't in the profile.
- **Output validation:** one comment per requested style, blanks/duplicates dropped, ≤1250 chars; a bad model answer is retried once, then returns 502.
- **Privacy:** nothing is stored. Logs hold only method, path, status, latency and the key label. Validation errors don't echo the submitted text. Don't enable request-body logging on your host or proxy.
