import hmac
import time
from collections import deque
from threading import Lock
from fastapi import Header, HTTPException, Request, status

from app.core.config import get_settings

_rate_lock = Lock()
_request_timestamps: deque[float] = deque()


def verify_api_key(
    request: Request,
    x_api_key: str | None = Header(default=None, alias="X-API-Key"),
) -> None:
    """Validates internal API key from X-API-Key header (never from query params)."""
    settings = get_settings()
    if "api_key" in request.query_params or "key" in request.query_params:
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail={"error_code": "INVALID_API_KEY", "message": "API key must not be sent in query parameters"},
        )

    expected = settings.face_api_key
    if not expected or not x_api_key or not hmac.compare_digest(x_api_key, expected):
        raise HTTPException(
            status_code=status.HTTP_401_UNAUTHORIZED,
            detail={"error_code": "INVALID_API_KEY", "message": "Invalid or missing internal API key"},
        )


def enforce_rate_limit() -> None:
    settings = get_settings()
    limit = settings.rate_limit_per_minute
    if limit <= 0:
        return
    now = time.monotonic()
    window_start = now - 60.0
    with _rate_lock:
        while _request_timestamps and _request_timestamps[0] < window_start:
            _request_timestamps.popleft()
        if len(_request_timestamps) >= limit:
            raise HTTPException(
                status_code=status.HTTP_429_TOO_MANY_REQUESTS,
                detail={"error_code": "RATE_LIMITED", "message": "Too many requests"},
            )
        _request_timestamps.append(now)
