package com.senai.backend_java.services;

import static com.senai.backend_java.services.Colunas.*;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.senai.backend_java.config.ApiException;
import com.senai.backend_java.config.AppProperties;
import com.senai.backend_java.dto.UploadDTO.EnvioValidadasRequest;
import com.senai.backend_java.dto.UploadDTO.LinhaEnvio;
import com.senai.backend_java.models.Usuario;
import com.senai.backend_java.services.ClienteValidacaoService.ResultadoLinha;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service                                                                            // serviço do Spring
public class UploadService {                                                        // REGRA DO UPLOAD: valida e ENCAMINHA ao Python
    private final ClienteValidacaoService validacao;                                // validador (as mesmas regras do front)
    private final AppProperties props;                                              // configurações
    private final PythonEtlService python;                                          // envia os dados ao Python
    private final JdbcTemplate jdbc;                                                // consulta lotes e estatísticas no PostgreSQL
    private final ObjectMapper json;                                                // parseia o JSON gravado em estatistica_lote

    public UploadService(ClienteValidacaoService validacao, AppProperties props,
                         PythonEtlService python, JdbcTemplate jdbc, ObjectMapper json) {
        this.validacao = validacao;
        this.props = props;
        this.python = python;
        this.jdbc = jdbc;
        this.json = json;
    }

    /**
     * Recebe as linhas que o Pinia validou no navegador.
     * Mesmo assim o Spring confere tudo de novo: nunca se confia apenas no navegador.
     */
    public Map<String, Object> receberValidadas(EnvioValidadasRequest req) {
        if (req == null || req.linhas() == null || req.linhas().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Não há linhas validadas para enviar.");
        }
        int maxLinhas = props.upload() == null || props.upload().maxLinhas() <= 0
                ? 5000 : props.upload().maxLinhas();
        if (req.linhas().size() > maxLinhas) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "A planilha passou do limite de " + maxLinhas + " linhas.");
        }
        String nome = nomeSeguro(req.arquivoNome());
        int descartadas = req.descartadas() == null ? 0 : Math.min(Math.max(0, req.descartadas()), maxLinhas);

        return registrar(nome, req.linhas(), descartadas);
    }

    /** Valida de novo e ENCAMINHA as linhas válidas ao Python. */
    private Map<String, Object> registrar(String nome, List<LinhaEnvio> brutas, int descartadas) {
        List<ResultadoLinha> resultado = validacao.validar(brutas);

        List<Map<String, Object>> validas = new ArrayList<>();
        List<String> rejeitadas = new ArrayList<>();
        int comAviso = 0;
        for (ResultadoLinha r : resultado) {
            if (!r.valida()) {
                rejeitadas.add("Linha " + r.numero() + ": " + String.join(" | ", r.erros()));
                continue;
            }
            if (!r.avisos().isEmpty()) comAviso++;
            validas.add(paraPython(r));
        }
        if (validas.isEmpty()) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "Nenhuma linha válida. Corrija a planilha e envie novamente.");
        }

        int recebidas = resultado.size() + descartadas;
        int invalidas = rejeitadas.size() + descartadas;
        Map<String, Object> respPython = python.enviar(nome, recebidas, invalidas, comAviso, validas);

        int linhasValidasFinais = validas.size();
        int linhasInvalidasFinais = invalidas;
        Object estObj = respPython.get("estatisticas");
        if (estObj instanceof Map<?, ?> estMap && estMap.get("qualidade") instanceof Map<?, ?> qual) {
            if (qual.get("linhasValidas") instanceof Number n) linhasValidasFinais = n.intValue();
            if (qual.get("linhasInvalidas") instanceof Number n) linhasInvalidasFinais = n.intValue();
        }

        Map<String, Object> saida = new LinkedHashMap<>();
        if (respPython.containsKey("loteId")) {
            saida.put("loteId", respPython.get("loteId"));
        }
        saida.put("arquivoNome", nome);
        saida.put("status", respPython.containsKey("loteId") ? "PROCESSADO" : "ERRO");
        saida.put("totalLinhas", recebidas);
        saida.put("linhasValidas", linhasValidasFinais);
        saida.put("linhasInvalidas", linhasInvalidasFinais);
        saida.put("linhasComAviso", comAviso);
        saida.put("rejeitadas", rejeitadas);
        if (estObj != null) {
            saida.put("estatisticas", estObj);
        }
        return saida;
    }

    /** Lista os últimos lotes visíveis para o usuário (ADMIN vê todos; usuário comum não vê os que ocultou). */
    public List<Map<String, Object>> listarLotes(Usuario usuario) {
        if (usuario == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida. Entre novamente.");
        }
        boolean admin = usuario.isAdmin();
        String sql = admin ? """
            SELECT id, arquivo_nome, enviado_em, status, total_linhas,
                   linhas_validas, linhas_invalidas, linhas_com_aviso, mensagem
            FROM upload_lote
            ORDER BY enviado_em DESC, id DESC
            LIMIT 20
        """ : """
            SELECT id, arquivo_nome, enviado_em, status, total_linhas,
                   linhas_validas, linhas_invalidas, linhas_com_aviso, mensagem
            FROM upload_lote u
            WHERE NOT EXISTS (
                SELECT 1 FROM upload_lote_oculto o
                WHERE o.lote_id = u.id AND o.usuario_id = ?
            )
            ORDER BY enviado_em DESC, id DESC
            LIMIT 20
        """;
        return jdbc.query(
                sql,
                ps -> {
                    if (!admin) ps.setLong(1, usuario.getId());
                },
                (rs, rowNum) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", rs.getLong("id"));
                    m.put("arquivoNome", rs.getString("arquivo_nome"));
                    LocalDateTime env = rs.getObject("enviado_em", LocalDateTime.class);
                    m.put("enviadoEm", env != null ? env.toInstant(ZoneOffset.UTC).toString() : null);
                    m.put("status", rs.getString("status"));
                    m.put("totalLinhas", rs.getInt("total_linhas"));
                    m.put("linhasValidas", rs.getInt("linhas_validas"));
                    m.put("linhasInvalidas", rs.getInt("linhas_invalidas"));
                    m.put("linhasComAviso", rs.getInt("linhas_com_aviso"));
                    m.put("mensagem", rs.getString("mensagem"));
                    return m;
                });
    }

    /** Devolve o último lote PROCESSADO e suas estatísticas (ou um lote específico por ID), respeitando visibilidade por usuário. */
    public Map<String, Object> buscarEstatisticaLote(Long loteId, Usuario usuario) {
        if (usuario == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida. Entre novamente.");
        }
        boolean admin = usuario.isAdmin();
        String filtroVisibilidade = admin ? "" : """
            AND NOT EXISTS (
                SELECT 1 FROM upload_lote_oculto o
                WHERE o.lote_id = u.id AND o.usuario_id = ?
            )
        """;
        String sql = loteId == null ? """
            SELECT u.id, u.arquivo_nome, u.enviado_em, u.status, u.total_linhas,
                   u.linhas_validas, u.linhas_invalidas, u.linhas_com_aviso, u.mensagem,
                   e.resultado
            FROM upload_lote u
            JOIN estatistica_lote e ON e.lote_id = u.id
            WHERE u.status = 'PROCESSADO'
        """ + filtroVisibilidade + """
            ORDER BY u.enviado_em DESC, u.id DESC
            LIMIT 1
        """ : """
            SELECT u.id, u.arquivo_nome, u.enviado_em, u.status, u.total_linhas,
                   u.linhas_validas, u.linhas_invalidas, u.linhas_com_aviso, u.mensagem,
                   e.resultado
            FROM upload_lote u
            LEFT JOIN estatistica_lote e ON e.lote_id = u.id
            WHERE u.id = ?
        """ + filtroVisibilidade;

        List<Map<String, Object>> rows = jdbc.query(
                sql,
                ps -> {
                    int idx = 1;
                    if (loteId != null) ps.setLong(idx++, loteId);
                    if (!admin) ps.setLong(idx, usuario.getId());
                },
                (rs, rowNum) -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("loteId", rs.getLong("id"));
                    m.put("arquivoNome", rs.getString("arquivo_nome"));
                    LocalDateTime env = rs.getObject("enviado_em", LocalDateTime.class);
                    m.put("enviadoEm", env != null ? env.toInstant(ZoneOffset.UTC).toString() : null);
                    m.put("status", rs.getString("status"));
                    m.put("totalLinhas", rs.getInt("total_linhas"));
                    m.put("linhasValidas", rs.getInt("linhas_validas"));
                    m.put("linhasInvalidas", rs.getInt("linhas_invalidas"));
                    m.put("linhasComAviso", rs.getInt("linhas_com_aviso"));
                    m.put("mensagem", rs.getString("mensagem"));
                    String resultadoStr = rs.getString("resultado");
                    if (resultadoStr != null && !resultadoStr.isBlank()) {
                        try {
                            m.put("estatisticas", json.readValue(resultadoStr, new TypeReference<Map<String, Object>>() {}));
                        } catch (JacksonException e) {
                            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR,
                                    "Não foi possível ler os dados estatísticos da planilha.");
                        }
                    }
                    return m;
                });
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Nenhum lote processado encontrado.");
        }
        return rows.get(0);
    }

    /**
     * ADMIN remove o lote completamente do banco (CASCADE).
     * Usuário comum apenas oculta o lote para sua própria conta em upload_lote_oculto.
     */
    public void removerLote(Long loteId, Usuario usuario) {
        if (usuario == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Sessão inválida. Entre novamente.");
        }
        if (usuario.isAdmin()) {
            int removidos = jdbc.update("DELETE FROM upload_lote WHERE id = ?", loteId);
            if (removidos == 0) {
                throw new ApiException(HttpStatus.NOT_FOUND, "Planilha não encontrada.");
            }
            return;
        }
        Integer existe = jdbc.queryForObject("SELECT COUNT(1) FROM upload_lote WHERE id = ?", Integer.class, loteId);
        if (existe == null || existe == 0) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Planilha não encontrada.");
        }
        jdbc.update(
                "INSERT INTO upload_lote_oculto (usuario_id, lote_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                usuario.getId(), loteId);
    }

    private Map<String, Object> paraPython(ResultadoLinha r) {
        Map<String, String> v = r.valores();
        String segBruto = vazioParaNulo(v.get(SEGMENTO));
        String segPadrao = segBruto == null ? null : Padronizacao.segmento(segBruto);
        String consBruto = vazioParaNulo(v.get(CONSULTOR));
        String consPadrao = consBruto == null ? null : Padronizacao.tituloNome(consBruto);
        String ufBruta = vazioParaNulo(v.get(UF));

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("linha", r.numero());
        m.put("codigo_cliente", vazioParaNulo(v.get(CODIGO)));
        m.put("nome_cliente", vazioParaNulo(v.get(NOME)));
        m.put("consultor", consPadrao != null && !consPadrao.isEmpty() ? consPadrao : consBruto);
        m.put("segmento", segPadrao != null ? segPadrao : segBruto);
        m.put("nivel_cliente", vazioParaNulo(v.get(NIVEL)));
        m.put("faturamento_anual", vazioParaNulo(v.get(FATURAMENTO)));
        m.put("servicos_contratados", vazioParaNulo(v.get(SERVICOS)));
        m.put("data_contratacao", vazioParaNulo(v.get(DATA)));
        m.put("cidade", vazioParaNulo(v.get(CIDADE)));
        m.put("uf", ufBruta == null ? null : ufBruta.toUpperCase(Locale.ROOT));
        return m;
    }

    private static String vazioParaNulo(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    private static String nomeSeguro(String original) {
        String nome = original == null ? "planilha" : original.replace('\\', '/');
        nome = nome.substring(nome.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}]", "").strip();
        if (nome.isEmpty()) nome = "planilha";
        return nome.length() > 255 ? nome.substring(nome.length() - 255) : nome;
    }
}
