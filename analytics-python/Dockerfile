# Dockerfile para deploy do servico analytics-python (contexto na raiz do repositorio)
FROM python:3.13-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1

WORKDIR /app

COPY analytics-python/requirements.txt ./requirements.txt
RUN pip install --no-cache-dir -r requirements.txt \
    && addgroup --system app && adduser --system --ingroup app app

COPY analytics-python/analise.py analytics-python/api.py analytics-python/banco.py analytics-python/config.py analytics-python/insights.py analytics-python/limpeza.py analytics-python/main.py ./
COPY database/schema.sql ./schema.sql
RUN chown -R app:app /app

USER app

ENV SCHEMA_PATH=/app/schema.sql
EXPOSE 8000

HEALTHCHECK --interval=30s --timeout=5s --start-period=15s --retries=3 \
  CMD python -c "import os, urllib.request; urllib.request.urlopen('http://127.0.0.1:' + os.getenv('PORT', '8000') + '/saude')" || exit 1

CMD ["sh", "-c", "exec uvicorn api:app --host 0.0.0.0 --port ${PORT:-8000}"]
