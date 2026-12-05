"""Turns model output into the strict response the app expects."""
from .config import Settings
from .llm import LLM, LLMBadOutput
from .prompts import SYSTEM, generate_prompt, regenerate_prompt
from .schemas import (
    Analysis,
    Comment,
    GenerateRequest,
    GenerateResponse,
    RegenerateRequest,
    RegenerateResponse,
)

MAX_COMMENT_CHARS = 1250  # LinkedIn's own limit
ATTEMPTS = 2


def _clean(text: object) -> str:
    if not isinstance(text, str):
        return ""
    t = text.strip().strip('"“”').strip()
    if len(t) > MAX_COMMENT_CHARS:
        cut = t[:MAX_COMMENT_CHARS]
        end = max(cut.rfind(". "), cut.rfind("? "), cut.rfind("! "))
        t = cut[: end + 1] if end > MAX_COMMENT_CHARS // 2 else cut.rstrip()
    return t


def _analysis(raw: object) -> Analysis:
    if not isinstance(raw, dict):
        return Analysis()

    def s(key: str, limit: int) -> str:
        v = raw.get(key)
        return v.strip()[:limit] if isinstance(v, str) else ""

    kws = raw.get("keywords")
    keywords = [k.strip()[:40] for k in kws if isinstance(k, str) and k.strip()][:5] if isinstance(kws, list) else []
    return Analysis(summary=s("summary", 240), topic=s("topic", 60), intent=s("intent", 200), keywords=keywords)


def _parse_generate(data: dict, styles: list[str]) -> GenerateResponse | None:
    items = data.get("comments")
    if not isinstance(items, list):
        return None
    by_style: dict[str, str] = {}
    seen: set[str] = set()
    for item in items:
        if not isinstance(item, dict):
            continue
        style = str(item.get("style", "")).strip().lower()
        text = _clean(item.get("text"))
        if style in styles and style not in by_style and text and text.lower() not in seen:
            by_style[style] = text
            seen.add(text.lower())
    comments = [Comment(style=s, text=by_style[s]) for s in styles if s in by_style]
    if len(comments) < min(3, len(styles)):
        return None
    return GenerateResponse(analysis=_analysis(data.get("analysis")), comments=comments)


async def generate(llm: LLM, req: GenerateRequest, settings: Settings) -> GenerateResponse:
    prompt = generate_prompt(req)
    for _ in range(ATTEMPTS):
        try:
            parsed = _parse_generate(await llm.complete_json(SYSTEM, prompt, settings.max_output_tokens), req.styles)
        except LLMBadOutput:
            continue
        if parsed:
            return parsed
    raise LLMBadOutput()


async def regenerate(llm: LLM, req: RegenerateRequest, settings: Settings) -> RegenerateResponse:
    prompt = regenerate_prompt(req)
    for _ in range(ATTEMPTS):
        try:
            data = await llm.complete_json(SYSTEM, prompt, settings.max_output_tokens // 3)
        except LLMBadOutput:
            continue
        raw = data.get("comment")
        text = _clean(raw.get("text") if isinstance(raw, dict) else None)
        if text and text.strip().lower() != req.currentComment.strip().lower():
            return RegenerateResponse(comment=Comment(style=req.style, text=text))
    raise LLMBadOutput()
