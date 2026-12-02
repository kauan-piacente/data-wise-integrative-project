"""API HTTP em FastAPI para o serviço de ETL em Python.

Recebe as linhas validadas pelo backend Java, executa a limpeza e a análise estatística
e grava os resultados no PostgreSQL.
"""
from contextlib import asynccontextmanager
import hmac
import logging
import os
import threading
from typing import Annotated, Any

from fastapi import Body, FastAPI, Header, HTTPException
from fastapi.middleware.cors import CORSMiddleware
import pandas as pd
from pydantic import BaseModel, Field

import config  # noqa: F401 - carrega as variáveis definidas no .env
from analise import calcular
from limpeza import tratar
from main import processar_lote

logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(name)s: %(message)s")
log = logging.getLogger("analytics")

_is_prod = os.getenv("APP_ENV", "").strip().lower() == "production"
_engine = None
_engine_lock = threading.Lock()


def _engine_azure():
    """Inicializa a conexão com o banco de forma thread-safe e reutiliza nas chamadas seguintes."""
    global _engine
    if _engine is None:
        with _engine_lock:
            if _engine is None:
                import banco
                _engine = banco.criar_engine()
    return _engine


@asynccontextmanager
async def lifespan(_app: FastAPI):
    yield
    global _engine
    with _engine_lock:
        if _engine is not None:
            _engine.dispose()
            _engine = None


app = FastAPI(
    title="DataWise — Analytics",
    version="1.0.0",
    lifespan=lifespan,
    docs_url=None if _is_prod else "/docs",
    redoc_url=None if _is_prod else "/redoc",
    openapi_url=None if _is_prod else "/openapi.json",
)


def _origens_cors() -> list[str]:
    """Lê as origens autorizadas da variável CORS_ORIGINS (separadas por vírgula)."""
    bruto = os.getenv("CORS_ORIGINS", "http://localhost:3000,http://localhost:5173").strip()
    origens = [o.strip().rstrip("/") for o in bruto.split(",") if o.strip()]
    return origens or ["http://localhost:3000", "http://localhost:5173"]


_cors_origins = _origens_cors()
_permite_wildcard = "*" in _cors_origins

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"] if _permite_wildcard else _cors_origins,
    allow_credentials=not _permite_wildcard,
    allow_methods=["GET", "POST", "DELETE", "OPTIONS"],
    allow_headers=["Content-Type", "X-ETL-Key"],
)


class Pedido(BaseModel):
    """Estrutura do JSON enviado pelo backend ao acionar o endpoint /etl."""
    arquivoNome: str = Field(default="planilha", min_length=1, max_length=255)
    recebidas: int = Field(ge=1, le=50000)
    invalidas: int = Field(default=0, ge=0, le=50000)
    comAviso: int = Field(default=0, ge=0, le=50000)
    linhas: list[dict[str, Any]] = Field(min_length=1, max_length=5000)


def _validar_chave(x_etl_key: str | None) -> None:
    """Confere o cabeçalho X-ETL-Key em tempo constante (fail-closed em produção)."""
    chave = os.getenv("ETL_API_KEY", "").strip()
    if _is_prod and not chave:
        raise HTTPException(status_code=503, detail="Serviço sem chave de autenticação configurada.")
    if chave and not hmac.compare_digest(x_etl_key or "", chave):
        raise HTTPException(status_code=401, detail="Chave de autenticação inválida.")


@app.get("/saude")
def saude() -> dict:
    """Rota de verificação rápida para confirmar se o serviço Python está no ar."""
    return {"status": "ok"}


@app.post("/etl")
def etl(pedido: Pedido, x_etl_key: str | None = Header(default=None)) -> dict:
    """Recebe o lote de clientes, executa o pipeline completo e grava no banco."""
    _validar_chave(x_etl_key)
    try:
        lote_id, payload = processar_lote(
            _engine_azure(), pedido.arquivoNome, pedido.linhas,
            pedido.recebidas, pedido.invalidas, pedido.comAviso,
        )
    except ValueError as e:
        raise HTTPException(status_code=422, detail=str(e)) from e
    except Exception as e:  # noqa: BLE001
        log.exception("Erro interno ao processar lote")
        raise HTTPException(status_code=500, detail="Erro interno ao processar a planilha.") from e
    return {"ok": True, "loteId": lote_id, "estatisticas": payload}


@app.get("/lotes")
def listar_lotes(x_etl_key: str | None = Header(default=None)) -> list[dict]:
    """Lista o histórico dos lotes mais recentes processados no banco."""
    _validar_chave(x_etl_key)
    import banco
    return banco.listar_lotes(_engine_azure())


@app.get("/lotes/ultimo")
def ultimo_lote(x_etl_key: str | None = Header(default=None)) -> dict:
    """Retorna os metadados e as estatísticas completas do último lote concluído."""
    _validar_chave(x_etl_key)
    import banco
    dados = banco.buscar_estatistica_lote(_engine_azure(), None)
    if not dados:
        raise HTTPException(status_code=404, detail="Nenhum lote processado encontrado.")
    return dados


@app.get("/lotes/{lote_id}")
def obter_lote(lote_id: int, x_etl_key: str | None = Header(default=None)) -> dict:
    """Retorna os metadados e as estatísticas de um lote específico pelo seu ID."""
    _validar_chave(x_etl_key)
    import banco
    dados = banco.buscar_estatistica_lote(_engine_azure(), lote_id)
    if not dados:
        raise HTTPException(status_code=404, detail="Lote não encontrado.")
    return dados


@app.delete("/lotes/{lote_id}")
def excluir_lote(lote_id: int, x_etl_key: str | None = Header(default=None)) -> dict:
    """Remove um lote processado e os registros associados no banco."""
    _validar_chave(x_etl_key)
    import banco
    if not banco.excluir_lote(_engine_azure(), lote_id):
        raise HTTPException(status_code=404, detail="Planilha não encontrada.")
    return {"ok": True}


@app.post("/testar")
def testar(
    linhas: Annotated[list[dict[str, Any]], Body(min_length=1, max_length=5000)],
    x_etl_key: str | None = Header(default=None),
) -> dict:
    """Executa a limpeza e o cálculo estatístico em memória, sem gravar nada no banco."""
    _validar_chave(x_etl_key)
    res = tratar(pd.DataFrame(linhas).astype(object))
    if res.tratado.empty:
        raise HTTPException(status_code=422, detail="Nenhuma linha válida após limpeza.")
    return calcular(res, len(linhas))
