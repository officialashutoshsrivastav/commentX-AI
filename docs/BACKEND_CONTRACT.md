# Backend contract

The app calls two endpoints on `COMMENTX_BASE_URL` (or the URL set in Settings). Auth is `Authorization: Bearer <access key>`. JSON, UTF-8. Your FastAPI service owns the OpenAI key, prompts, rate limiting and token caps.

The app sends **no screenshots**, only reviewed post text. Profile and history are **not stored server-side**: the profile rides along with each request (omitted entirely when the user turns off *Send profile details*). The suggested `/profile` and `/history` endpoints are therefore not needed; history lives on the device.

## POST `/api/v1/generate-comments`

Request:

```json
{
  "post": { "author": "Priya Sharma", "text": "…≤3000 chars…", "hashtags": ["#Android"], "techTerms": ["Android"] },
  "profile": {
    "fullName": "", "headline": "", "about": "≤600", "skills": [], "programmingLanguages": [],
    "frameworks": [], "technologies": [], "interests": [],
    "projects": [{ "name": "", "description": "" }],
    "experience": [{ "role": "", "company": "", "summary": "" }],
    "education": [{ "degree": "", "institution": "" }]
  },
  "preferences": {
    "language": "en | hi | hinglish", "tone": "professional|friendly|confident|humble|enthusiastic|analytical",
    "expertise": "beginner|intermediate|advanced|expert", "formality": "casual|balanced|formal",
    "length": "short|medium|long", "personality": "≤200 chars free text"
  },
  "styles": ["professional", "technical", "insightful", "conversational", "question"],
  "rules": ["…hard rules to put in the system prompt…"]
}
```

`profile` may be `null`. Response (extra fields ignored):

```json
{
  "analysis": { "summary": "", "topic": "", "intent": "", "keywords": [] },
  "comments": [ { "style": "technical", "text": "…" } ]
}
```

The app trims, drops blanks/duplicates, and caps each comment at 1250 chars.

## POST `/api/v1/regenerate-comment`

```json
{
  "post": { … same as above … }, "profile": { … } , "preferences": { … },
  "style": "technical",
  "action": "regenerate | shorten | expand | change_tone",
  "tone": "friendly",
  "currentComment": "…",
  "rules": [ … ]
}
```

Response: `{ "comment": { "style": "technical", "text": "…" } }`

## Status codes the app handles

| Code | Shown to user as |
|---|---|
| 401 / 403 | access key rejected → check Settings |
| 429 | slow down, try in a minute |
| 400 / 413 / 422 | couldn't process this post |
| 5xx | AI service having trouble |
| timeout (45 s read) | took too long |
| no network | no connection |

Response bodies are never shown or logged by the app. Please don't log post text or profile on the server either.
