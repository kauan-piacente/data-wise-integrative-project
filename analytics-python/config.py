"""Configuração de acesso ao banco de dados PostgreSQL a partir do arquivo .env ou variáveis de ambiente."""
import os
from pathlib import Path
from dotenv import load_dotenv
from sqlalchemy.engine import URL, make_url

# Carrega as variáveis definidas no arquivo .env desta pasta durante o desenvolvimento local
load_dotenv(Path(__file__).resolve().parent / ".env")


def database_url() -> URL:
    """Monta a URL de conexão do SQLAlchemy usando o driver psycopg.

    Aceita DATABASE_URL (formato padrão de provedores em nuvem) ou as variáveis separadas DB_*.
    """
    raw_url = os.getenv("DATABASE_URL", "").strip()
    if raw_url:
        if raw_url.startswith("postgres://"):
            raw_url = "postgresql+psycopg://" + raw_url[len("postgres://"):]
        elif raw_url.startswith("postgresql://"):
            raw_url = "postgresql+psycopg://" + raw_url[len("postgresql://"):]
        return make_url(raw_url)

    return URL.create(
        "postgresql+psycopg",
        username=os.getenv("DB_USER", "cti"),
        password=os.getenv("DB_PASSWORD", "cti123"),
        host=os.getenv("DB_HOST", "localhost"),
        port=int(os.getenv("DB_PORT", "5432")),
        database=os.getenv("DB_NAME", "data-wize"),
        query={"sslmode": os.getenv("DB_SSLMODE", "prefer")},
    )
