"""Camada de persistência: gerencia a conexão com o PostgreSQL, cria lotes e grava os resultados do ETL."""
from __future__ import annotations

import json
import logging
import os
from datetime import datetime, timezone
from pathlib import Path

import pandas as pd
from sqlalchemy import create_engine, text
from sqlalchemy.engine import Engine
from sqlalchemy.exc import OperationalError

from config import database_url

log = logging.getLogger("analytics")
TABELAS_AUXILIARES = frozenset({"consultor", "segmento", "servico"})


def _resolver_schema_path() -> Path:
    """Localiza o arquivo schema.sql tanto no monorepo quanto em containers isolados."""
    custom = os.getenv("SCHEMA_PATH", "").strip()
    if custom:
        return Path(custom)
    raiz_modulo = Path(__file__).resolve().parent
    candidatos = [
        raiz_modulo.parent / "database" / "schema.sql",
        raiz_modulo / "schema.sql",
    ]
    for caminho in candidatos:
        if caminho.exists():
            return caminho
    return candidatos[0]


SCHEMA_PATH = _resolver_schema_path()


def criar_engine(garantir_banco: bool = True) -> Engine:
    """Abre a conexão com o PostgreSQL e garante que o banco e as tabelas existam."""
    url = database_url()
    engine = create_engine(url, pool_pre_ping=True, pool_recycle=300)
    if garantir_banco:
        try:
            with engine.connect() as conn:
                conn.execute(text("SELECT 1"))
        except OperationalError as exc:
            alvo = url.database or "data-wize"
            # Caso o banco ainda não exista no servidor PostgreSQL, cria automaticamente
            if f'database "{alvo}" does not exist' in str(exc):
                log.info("Database '%s' não encontrado; criando no servidor...", alvo)
                url_admin = url.set(database="postgres")
                eng_admin = create_engine(url_admin, isolation_level="AUTOCOMMIT")
                try:
                    with eng_admin.connect() as conn_admin:
                        nome_seguro = alvo.replace('"', '""')
                        conn_admin.execute(text(f'CREATE DATABASE "{nome_seguro}"'))
                        log.info("Database '%s' criado com sucesso.", alvo)
                finally:
                    eng_admin.dispose()
            else:
                raise
        garantir_schema(engine)
    return engine


def garantir_schema(engine: Engine) -> None:
    """Executa o arquivo database/schema.sql de forma não destrutiva para garantir as tabelas."""
    if not SCHEMA_PATH.exists():
        log.warning("Arquivo de schema não encontrado em %s; pulando verificação.", SCHEMA_PATH)
        return
    sql_script = SCHEMA_PATH.read_text(encoding="utf-8")
    if not sql_script.strip() or "CREATE TABLE" not in sql_script.upper():
        return
    with engine.begin() as conn:
        for comando in sql_script.split(";"):
            linhas_uteis = [
                linha for linha in comando.splitlines()
                if linha.strip() and not linha.strip().startswith("--")
            ]
            cmd = "\n".join(linhas_uteis).strip()
            if cmd:
                conn.execute(text(cmd))


def agora_utc() -> datetime:
    """Retorna a data e hora atual em UTC sem fuso horário, no mesmo formato usado pelo backend Java."""
    return datetime.now(timezone.utc).replace(tzinfo=None)


def criar_lote(engine: Engine, arquivo_nome: str, recebidas: int,
               invalidas: int, validas: int, com_aviso: int) -> int:
    """Registra o início do processamento na tabela upload_lote e devolve o ID gerado."""
    with engine.begin() as conn:
        return int(conn.execute(
            text("INSERT INTO upload_lote (arquivo_nome, enviado_em, status, total_linhas, "
                 "linhas_validas, linhas_invalidas, linhas_com_aviso, mensagem) "
                 "VALUES (:a, :e, 'PROCESSANDO', :t, :v, :i, :c, 'Processamento em andamento...') RETURNING id"),
            {"a": arquivo_nome[:255], "e": agora_utc(), "t": recebidas,
             "v": validas, "i": invalidas, "c": com_aviso}).scalar_one())


def marcar_erro(engine: Engine, lote_id: int, mensagem: str) -> None:
    """Atualiza o status do lote para ERRO e registra a mensagem sanitizada."""
    with engine.begin() as conn:
        conn.execute(text("UPDATE upload_lote SET status = 'ERRO', mensagem = :m WHERE id = :id"),
                     {"id": lote_id, "m": mensagem[:480]})


def _resolver_ids_lote(conn, tabela: str, nomes: set[str]) -> dict[str, int]:
    """Insere em lote os nomes ausentes e retorna o mapa nome -> id para a tabela auxiliar."""
    if tabela not in TABELAS_AUXILIARES:
        raise ValueError(f"Tabela auxiliar não permitida: {tabela}")
    if not nomes:
        return {}
    lista = [{"n": nome} for nome in sorted(nomes)]
    conn.execute(text(f"INSERT INTO {tabela} (nome) VALUES (:n) ON CONFLICT (nome) DO NOTHING"), lista)
    rows = conn.execute(
        text(f"SELECT id, nome FROM {tabela} WHERE nome = ANY(:nomes)"),
        {"nomes": list(nomes)},
    ).all()
    return {str(r.nome): int(r.id) for r in rows}


def gravar_resultado(engine: Engine, lote_id: int, tratado: pd.DataFrame, payload: dict,
                     rejeitadas_etl: int, total_recebidas: int) -> None:
    """Salva clientes, contratos e estatísticas do lote em lote dentro de uma única transação."""
    with engine.begin() as conn:
        conn.execute(text("DELETE FROM cliente WHERE lote_id = :l"), {"l": lote_id})
        conn.execute(text("DELETE FROM estatistica_lote WHERE lote_id = :l"), {"l": lote_id})

        nomes_consultores = {str(v)[:120] for v in tratado["consultor"] if isinstance(v, str) and v}
        nomes_segmentos = {str(v)[:40] for v in tratado["segmento"] if isinstance(v, str) and v}
        nomes_servicos = {
            str(s)[:120]
            for lista in tratado["servicos"]
            for s in lista
            if isinstance(s, str) and s
        }

        consultores = _resolver_ids_lote(conn, "consultor", nomes_consultores)
        segmentos = _resolver_ids_lote(conn, "segmento", nomes_segmentos)
        servicos = _resolver_ids_lote(conn, "servico", nomes_servicos)

        clientes_params = []
        for r in tratado.itertuples(index=False):
            clientes_params.append({
                "lote": lote_id,
                "codigo": r.codigo_cliente[:60],
                "nome": r.nome_cliente[:255],
                "consultor": consultores[r.consultor[:120]],
                "segmento": segmentos[r.segmento[:40]],
                "nivel": r.nivel_cliente,
                "fat": round(float(r.faturamento_anual), 2),
                "cidade": r.cidade[:120] if isinstance(r.cidade, str) else None,
                "uf": r.uf if isinstance(r.uf, str) else None,
            })

        if clientes_params:
            conn.execute(text("""
                INSERT INTO cliente (lote_id, codigo_cti, nome, consultor_id, segmento_id, nivel, faturamento_anual, cidade, uf)
                VALUES (:lote, :codigo, :nome, :consultor, :segmento, :nivel, :fat, :cidade, :uf)
            """), clientes_params)

            rows_cli = conn.execute(
                text("SELECT id, codigo_cti FROM cliente WHERE lote_id = :l"),
                {"l": lote_id},
            ).all()
            ids_cliente = {str(row.codigo_cti): int(row.id) for row in rows_cli}

            contratos_params = []
            for r in tratado.itertuples(index=False):
                cid = ids_cliente.get(r.codigo_cliente[:60])
                if cid is None:
                    continue
                data_c = r.data_contratacao.date()
                for nome_servico in r.servicos:
                    sid = servicos.get(nome_servico[:120])
                    if sid is not None:
                        contratos_params.append({"c": cid, "s": sid, "d": data_c})

            if contratos_params:
                conn.execute(text("""
                    INSERT INTO contrato (cliente_id, servico_id, data_contratacao)
                    VALUES (:c, :s, :d)
                    ON CONFLICT (cliente_id, servico_id) DO NOTHING
                """), contratos_params)

        conn.execute(text("INSERT INTO estatistica_lote (lote_id, gerado_em, resultado) VALUES (:l, :g, :r)"),
                     {"l": lote_id, "g": agora_utc(), "r": json.dumps(payload, ensure_ascii=False)})

        linhas_validas = int(len(tratado))
        linhas_invalidas = max(0, int(total_recebidas - linhas_validas))
        mensagem = f"Importação concluída: {linhas_validas} clientes analisados"
        if rejeitadas_etl:
            mensagem += f", {rejeitadas_etl} linhas ignoradas por inconsistência"
        conn.execute(text("""
            UPDATE upload_lote
            SET status = 'PROCESSADO',
                linhas_validas = :v,
                linhas_invalidas = :i,
                mensagem = :m
            WHERE id = :id
        """), {"id": lote_id, "v": linhas_validas, "i": linhas_invalidas, "m": mensagem + "."})

    log.info("Lote %s gravado: %s clientes, %s consultores, %s segmentos, %s serviços",
             lote_id, len(tratado), len(consultores), len(segmentos), len(servicos))


def listar_lotes(engine: Engine, limite: int = 20) -> list[dict]:
    """Retorna os lotes mais recentes registrados no banco de dados."""
    with engine.connect() as conn:
        linhas = conn.execute(text("""
            SELECT id, arquivo_nome, enviado_em, status, total_linhas,
                   linhas_validas, linhas_invalidas, linhas_com_aviso, mensagem
            FROM upload_lote
            ORDER BY enviado_em DESC, id DESC
            LIMIT :lim
        """), {"lim": limite}).mappings().all()
        return [
            {
                "id": int(r["id"]),
                "arquivoNome": r["arquivo_nome"],
                "enviadoEm": r["enviado_em"].replace(tzinfo=timezone.utc).isoformat() if r["enviado_em"] else None,
                "status": r["status"],
                "totalLinhas": int(r["total_linhas"]),
                "linhasValidas": int(r["linhas_validas"]),
                "linhasInvalidas": int(r["linhas_invalidas"]),
                "linhasComAviso": int(r["linhas_com_aviso"]),
                "mensagem": r["mensagem"],
            }
            for r in linhas
        ]


def buscar_estatistica_lote(engine: Engine, lote_id: int | None = None) -> dict | None:
    """Busca os dados e as estatísticas de um lote específico ou do último lote concluído."""
    with engine.connect() as conn:
        if lote_id is None:
            row = conn.execute(text("""
                SELECT u.id, u.arquivo_nome, u.enviado_em, u.status, u.total_linhas,
                       u.linhas_validas, u.linhas_invalidas, u.linhas_com_aviso, u.mensagem,
                       e.gerado_em, e.resultado
                FROM upload_lote u
                JOIN estatistica_lote e ON e.lote_id = u.id
                WHERE u.status = 'PROCESSADO'
                ORDER BY u.enviado_em DESC, u.id DESC
                LIMIT 1
            """)).mappings().first()
        else:
            row = conn.execute(text("""
                SELECT u.id, u.arquivo_nome, u.enviado_em, u.status, u.total_linhas,
                       u.linhas_validas, u.linhas_invalidas, u.linhas_com_aviso, u.mensagem,
                       e.gerado_em, e.resultado
                FROM upload_lote u
                LEFT JOIN estatistica_lote e ON e.lote_id = u.id
                WHERE u.id = :id
            """), {"id": lote_id}).mappings().first()
        if not row:
            return None
        estatisticas = json.loads(row["resultado"]) if row["resultado"] else None
        return {
            "loteId": int(row["id"]),
            "arquivoNome": row["arquivo_nome"],
            "enviadoEm": row["enviado_em"].replace(tzinfo=timezone.utc).isoformat() if row["enviado_em"] else None,
            "status": row["status"],
            "totalLinhas": int(row["total_linhas"]),
            "linhasValidas": int(row["linhas_validas"]),
            "linhasInvalidas": int(row["linhas_invalidas"]),
            "linhasComAviso": int(row["linhas_com_aviso"]),
            "mensagem": row["mensagem"],
            "estatisticas": estatisticas,
        }


def excluir_lote(engine: Engine, lote_id: int) -> bool:
    """Remove um lote e todos os registros vinculados (clientes, contratos e estatísticas)."""
    with engine.begin() as conn:
        res = conn.execute(text("DELETE FROM upload_lote WHERE id = :id"), {"id": lote_id})
        return res.rowcount > 0
