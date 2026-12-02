package com.senai.backend_java.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Garante de forma idempotente as tabelas e colunas utilizadas pelo backend Java
 * sem executar operacoes destrutivas (nunca usa DROP TABLE).
 */
@Component
@Order(1)
public class SchemaInicializador implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    public SchemaInicializador(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS usuarios (
                id            BIGSERIAL PRIMARY KEY,
                nome          VARCHAR(120) NOT NULL,
                email         VARCHAR(160) NOT NULL UNIQUE,
                senha_hash    VARCHAR(255) NOT NULL,
                matricula     VARCHAR(30),
                turma         VARCHAR(60),
                profile       VARCHAR(20)  NOT NULL DEFAULT 'USER',
                status        VARCHAR(20)  NOT NULL DEFAULT 'PENDENTE',
                token_version INTEGER      NOT NULL DEFAULT 0,
                criado_em     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
            )
        """);
        jdbc.execute("ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS token_version INTEGER NOT NULL DEFAULT 0");

        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS token_recuperacao_senha (
                id          BIGSERIAL PRIMARY KEY,
                usuario_id  BIGINT       NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
                codigo_hash VARCHAR(255) NOT NULL,
                expira_em   TIMESTAMP    NOT NULL,
                tentativas  INTEGER      NOT NULL DEFAULT 0,
                usado       BOOLEAN      NOT NULL DEFAULT FALSE,
                criado_em   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
            )
        """);
        jdbc.execute("ALTER TABLE token_recuperacao_senha ADD COLUMN IF NOT EXISTS tentativas INTEGER NOT NULL DEFAULT 0");

        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS upload_lote (
                id                BIGSERIAL PRIMARY KEY,
                arquivo_nome      VARCHAR(255) NOT NULL,
                enviado_em        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                status            VARCHAR(30)  NOT NULL DEFAULT 'PROCESSANDO',
                total_linhas      INTEGER      NOT NULL DEFAULT 0,
                linhas_validas    INTEGER      NOT NULL DEFAULT 0,
                linhas_invalidas  INTEGER      NOT NULL DEFAULT 0,
                linhas_com_aviso  INTEGER      NOT NULL DEFAULT 0,
                mensagem          VARCHAR(500)
            )
        """);

        jdbc.execute("""
            CREATE TABLE IF NOT EXISTS upload_lote_oculto (
                usuario_id  BIGINT    NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
                lote_id     BIGINT    NOT NULL REFERENCES upload_lote(id) ON DELETE CASCADE,
                ocultado_em TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (usuario_id, lote_id)
            )
        """);
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_upload_lote_oculto_usuario ON upload_lote_oculto(usuario_id)");
    }
}
