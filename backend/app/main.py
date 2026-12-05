import logging
import time
import uuid

from fastapi import Depends, FastAPI, Request
from fastapi.exceptions import RequestValidationError
from fastapi.responses import JSONResponse

from . import service
from .config import Settings, get_settings
from .llm import LLM, LLMError, OpenAILLM
from .schemas import GenerateRequest, GenerateResponse, RegenerateRequest, RegenerateResponse
from .security import RateLimiter, authenticate, rate_limit

log = logging.getLogger("commentx")


def create_app(settings: Settings | None = None, llm: LLM | None = None) -> FastAPI:
    settings = settings or get_settings()
    keys = settings.parsed_keys()
    if not keys:
        raise RuntimeError("Set API_KEYS (label:secret, 16+ char secret). The server refuses to run without authentication.")
    if llm is None:
        if not settings.openai_api_key:
            raise RuntimeError("Set OPENAI_API_KEY on the server.")
        llm = OpenAILLM(settings)

    app = FastAPI(title="CommentX AI backend", docs_url=None, redoc_url=None, openapi_url=None)
    app.state.settings = settings
    app.state.keys = keys
    app.state.llm = llm
    app.state.limiter = RateLimiter(settings.rate_limit_per_minute, settings.daily_limit)

    @app.middleware("http")
    async def guard(request: Request, call_next):
        started = time.monotonic()
        request_id = uuid.uuid4().hex[:12]
        try:
            declared = int(request.headers.get("content-length", "0"))
        except ValueError:
            declared = 0
        if declared > settings.max_body_bytes:
            response = JSONResponse({"detail": "Request too large."}, status_code=413)
        else:
            response = await call_next(request)
        response.headers["X-Request-ID"] = request_id
        # Metadata only. Request bodies (post text, profile) are never logged.
        log.info(
            "id=%s %s %s -> %s %dms key=%s",
            request_id, request.method, request.url.path, response.status_code,
            int((time.monotonic() - started) * 1000), getattr(request.state, "label", "-"),
        )
        return response

    @app.exception_handler(RequestValidationError)
    async def validation_error(_: Request, exc: RequestValidationError):
        # Default handler echoes the submitted input; return only where and why.
        errors = [{"loc": [str(p) for p in e["loc"]], "msg": e["msg"]} for e in exc.errors()]
        return JSONResponse({"detail": errors}, status_code=422)

    @app.exception_handler(LLMError)
    async def llm_error(_: Request, exc: LLMError):
        return JSONResponse({"detail": exc.public_message}, status_code=exc.http_status)

    @app.get("/health")
    async def health():
        return {"status": "ok"}

    guards = [Depends(authenticate), Depends(rate_limit)]

    @app.post("/api/v1/generate-comments", response_model=GenerateResponse, dependencies=guards)
    async def generate_comments(body: GenerateRequest, request: Request):
        return await service.generate(request.app.state.llm, body, settings)

    @app.post("/api/v1/regenerate-comment", response_model=RegenerateResponse, dependencies=guards)
    async def regenerate_comment(body: RegenerateRequest, request: Request):
        return await service.regenerate(request.app.state.llm, body, settings)

    return app


def build() -> FastAPI:
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(name)s %(message)s")
    return create_app()
