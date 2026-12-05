import hmac
import threading
import time
from collections import defaultdict, deque
from datetime import datetime, timezone

from fastapi import HTTPException, Request


class RateLimiter:
    """Per-key limits: N requests per rolling minute and M per UTC day.

    In-memory, so it's per process. Run one worker, or swap this for Redis if you scale out.
    """

    def __init__(self, per_minute: int, per_day: int, clock=time.monotonic, today=None):
        self.per_minute = per_minute
        self.per_day = per_day
        self._clock = clock
        self._today = today or (lambda: datetime.now(timezone.utc).date())
        self._recent: dict[str, deque[float]] = defaultdict(deque)
        self._daily: dict[str, tuple[object, int]] = {}
        self._lock = threading.Lock()

    def check(self, key: str) -> int | None:
        """Records a request. Returns seconds to wait if the caller is over a limit, else None."""
        now = self._clock()
        with self._lock:
            day = self._today()
            d_day, d_count = self._daily.get(key, (day, 0))
            if d_day != day:
                d_day, d_count = day, 0
            if d_count >= self.per_day:
                return 3600
            q = self._recent[key]
            while q and now - q[0] >= 60:
                q.popleft()
            if len(q) >= self.per_minute:
                return max(1, int(60 - (now - q[0])) + 1)
            q.append(now)
            self._daily[key] = (d_day, d_count + 1)
            return None


def authenticate(request: Request) -> str:
    """Bearer access key -> label. Constant-time comparison against every configured key."""
    header = request.headers.get("authorization", "")
    scheme, _, token = header.partition(" ")
    token = token.strip()
    label_found: str | None = None
    if scheme.lower() == "bearer" and token:
        for label, secret in request.app.state.keys.items():
            if hmac.compare_digest(token.encode(), secret.encode()):
                label_found = label  # no early exit: timing doesn't reveal which key matched
    if label_found is None:
        raise HTTPException(401, "Invalid or missing access key.", headers={"WWW-Authenticate": "Bearer"})
    request.state.label = label_found
    return label_found


def rate_limit(request: Request) -> None:
    label = getattr(request.state, "label", "anonymous")
    wait = request.app.state.limiter.check(label)
    if wait is not None:
        raise HTTPException(429, "Too many requests. Try again later.", headers={"Retry-After": str(wait)})
