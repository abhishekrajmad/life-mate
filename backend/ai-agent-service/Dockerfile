FROM python:3.11-slim AS build

ENV UV_COMPILE_BYTECODE=1 \
    UV_LINK_MODE=copy \
    UV_PROJECT_ENVIRONMENT=/opt/venv

WORKDIR /app
COPY --from=ghcr.io/astral-sh/uv:0.13.8 /uv /uvx /bin/
COPY backend/ai-agent-service/pyproject.toml backend/ai-agent-service/uv.lock ./
RUN uv sync --frozen --no-dev --no-install-project

FROM python:3.11-slim

ENV PATH="/opt/venv/bin:${PATH}" \
    PYTHONPATH=/app \
    PYTHONDONTWRITEBYTECODE=1

WORKDIR /app
RUN groupadd --system --gid 10001 app \
    && useradd --system --uid 10001 --gid app --home-dir /app app
COPY --from=build --chown=app:app /opt/venv /opt/venv
COPY --chown=app:app backend/ai-agent-service/app ./app

USER app
EXPOSE 8000
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
