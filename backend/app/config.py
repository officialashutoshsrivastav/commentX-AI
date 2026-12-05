from functools import lru_cache

from pydantic import field_validator
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_file=".env", extra="ignore")

    # Secret. Lives only on the server; never ships in the APK.
    openai_api_key: str = ""
    openai_model: str = "gpt-4o-mini"
    # Set OPENAI_TEMPERATURE= (empty) for models that only accept the default.
    openai_temperature: float | None = 0.8

    # Access keys you hand to app users, as "label:secret" pairs separated by commas.
    # Example: API_KEYS=ashutosh:3f9c...,tester:a81b...
    api_keys: str = ""

    rate_limit_per_minute: int = 10
    daily_limit: int = 200
    llm_timeout_seconds: float = 30.0
    max_output_tokens: int = 900
    max_body_bytes: int = 32_768

    @field_validator("rate_limit_per_minute", "daily_limit", "max_output_tokens", "max_body_bytes")
    @classmethod
    def _positive(cls, v: int) -> int:
        if v <= 0:
            raise ValueError("must be positive")
        return v

    def parsed_keys(self) -> dict[str, str]:
        """label -> secret."""
        out: dict[str, str] = {}
        for part in self.api_keys.split(","):
            part = part.strip()
            if not part:
                continue
            label, sep, secret = part.partition(":")
            if not sep or not label.strip() or len(secret.strip()) < 16:
                raise ValueError("API_KEYS entries must look like label:secret with a secret of 16+ characters")
            out[label.strip()] = secret.strip()
        return out


@lru_cache
def get_settings() -> Settings:
    return Settings()
