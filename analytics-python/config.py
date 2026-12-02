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
    sslmode = os.getenv("DB_SSLMODE", "").strip()
    if raw_url:
        if raw_url.startswith("postgres://"):
            raw_url = "postgresql+psycopg://" + raw_url[len("postgres://"):]
        elif raw_url.startswith("postgresql://"):
            raw_url = "postgresql+psycopg://" + raw_url[len("postgresql://"):]
        url = make_url(raw_url)
        if sslmode and "sslmode" not in url.query:
            url = url.update_query_dict({"sslmode": sslmode})
        return url

    porta = int(os.getenv("DB_PORT") or "5432")
    return URL.create(
        "postgresql+psycopg",
        username=os.getenv("DB_USER", "postgres"),
        password=os.getenv("DB_PASSWORD", ""),
        host=os.getenv("DB_HOST", "localhost"),
        port=porta,
        database=os.getenv("DB_NAME", "data-wize"),
        query={"sslmode": sslmode or "prefer"},
    )
