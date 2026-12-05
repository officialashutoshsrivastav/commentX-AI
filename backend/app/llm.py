import json
import logging
from typing import Protocol

import openai
from openai import AsyncOpenAI

from .config import Settings

log = logging.getLogger("commentx.llm")


class LLMError(Exception):
    """Upstream AI problem. Message is safe to show; never contains prompt content."""

    http_status = 502
    public_message = "The AI service is unavailable right now. Please try again shortly."


class LLMTimeout(LLMError):
    http_status = 504
    public_message = "The AI took too long to respond. Please try again."


class LLMBadOutput(LLMError):
    public_message = "The AI returned an unusable answer. Please try again."


class LLM(Protocol):
    async def complete_json(self, system: str, user: str, max_tokens: int) -> dict: ...


class OpenAILLM:
    def __init__(self, settings: Settings):
        self._model = settings.openai_model
        self._temperature = settings.openai_temperature
        self._client = AsyncOpenAI(
            api_key=settings.openai_api_key,
            timeout=settings.llm_timeout_seconds,
            max_retries=1,
        )

    async def complete_json(self, system: str, user: str, max_tokens: int) -> dict:
        kwargs: dict = dict(
            model=self._model,
            messages=[{"role": "system", "content": system}, {"role": "user", "content": user}],
            response_format={"type": "json_object"},
            max_completion_tokens=max_tokens,
        )
        if self._temperature is not None:
            kwargs["temperature"] = self._temperature
        try:
            resp = await self._client.chat.completions.create(**kwargs)
        except openai.APITimeoutError as e:
            raise LLMTimeout() from e
        except openai.APIError as e:  # connection, rate limit, 5xx, auth to OpenAI...
            # Log the class only: error bodies can echo prompt text.
            log.warning("openai call failed: %s", type(e).__name__)
            raise LLMError() from e

        if resp.usage:
            log.info("tokens prompt=%s completion=%s", resp.usage.prompt_tokens, resp.usage.completion_tokens)
        content = resp.choices[0].message.content if resp.choices else None
        try:
            data = json.loads(content or "")
        except (TypeError, ValueError) as e:
            raise LLMBadOutput() from e
        if not isinstance(data, dict):
            raise LLMBadOutput()
        return data
