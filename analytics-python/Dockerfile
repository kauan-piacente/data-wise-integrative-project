# Dockerfile para deploy do servico analytics-python (contexto na raiz do repositorio)
FROM python:3.13-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    PIP_NO_CACHE_DIR=1

WORKDIR /app

COPY analytics-python/requirements.txt ./requirements.txt
RUN pip install --upgrade pip && pip install -r requirements.txt

COPY analytics-python/*.py ./
COPY analytics-python/amostras ./amostras
COPY database/schema.sql ./schema.sql

ENV SCHEMA_PATH=/app/schema.sql
EXPOSE 8000

CMD ["sh", "-c", "uvicorn api:app --host 0.0.0.0 --port ${PORT:-8000}"]
