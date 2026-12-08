FROM python:3.11-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1 \
    TZ=Asia/Ho_Chi_Minh

RUN apt-get update && apt-get install -y --no-install-recommends \
    libgomp1 \
    curl \
    tzdata \
    && rm -rf /var/lib/apt/lists/*

RUN useradd --create-home --shell /usr/sbin/nologin appuser
WORKDIR /app

COPY requirements.txt .
RUN python -m pip install --requirement requirements.txt

COPY --chown=appuser:appuser app ./app
COPY --chown=appuser:appuser models ./models

USER appuser

EXPOSE 8001

HEALTHCHECK --interval=15s --timeout=5s --start-period=15s --retries=3 \
    CMD curl -fsS --max-time 4 "http://127.0.0.1:${PORT:-8001}/internal/v1/health" \
        | grep -Eq '"model_loaded"[[:space:]]*:[[:space:]]*true'

CMD ["sh", "-c", "exec uvicorn app.main:app --host 0.0.0.0 --port \"${PORT:-8001}\" --no-proxy-headers"]
