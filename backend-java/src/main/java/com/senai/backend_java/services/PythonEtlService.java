package com.senai.backend_java.services;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import com.senai.backend_java.config.ApiException;
import com.senai.backend_java.config.AppProperties;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

/**
 * Cliente HTTP responsável por encaminhar os lotes validados ao serviço de ETL em Python (FastAPI).
 */
@Component
public class PythonEtlService {
    private static final Logger log = LoggerFactory.getLogger(PythonEtlService.class.getName());

    private final URI uri;
    private final String chave;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ObjectMapper json;

    public PythonEtlService(AppProperties props, ObjectMapper json) {
        String rawUrl = props.etl() == null || props.etl().url() == null || props.etl().url().isBlank()
                ? "http://localhost:8000/etl" : props.etl().url().trim();
        this.uri = URI.create(rawUrl);
        this.chave = props.etl() == null || props.etl().key() == null ? "" : props.etl().key().trim();
        if (this.chave.isEmpty()) {
            log.warn("app.etl.key (ETL_KEY) está vazio: chamadas ao serviço Python seguirão sem autenticação.");
        }
        this.json = json;
    }

    /** Envia as linhas válidas para a API do Python e retorna a resposta processada. */
    public Map<String, Object> enviar(String arquivoNome, int recebidas, int invalidas, int comAviso,
                                      List<Map<String, Object>> linhas) {
        Map<String, Object> pedido = new LinkedHashMap<>();
        pedido.put("arquivoNome", arquivoNome);
        pedido.put("recebidas", recebidas);
        pedido.put("invalidas", invalidas);
        pedido.put("comAviso", comAviso);
        pedido.put("linhas", linhas);
        log.info("Enviando {} linhas ao serviço de análise: POST {}", linhas.size(), uri);
        try {
            HttpRequest.Builder req = HttpRequest.newBuilder(uri)
                    .timeout(Duration.ofMinutes(5))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .POST(HttpRequest.BodyPublishers.ofByteArray(json.writeValueAsBytes(pedido)));
            String corpoResposta = chamar(req);
            if (corpoResposta == null || corpoResposta.isBlank()) {
                return Map.of("ok", true);
            }
            return json.readValue(corpoResposta, new TypeReference<Map<String, Object>>() {});
        } catch (JacksonException e) {
            log.error("Erro ao interpretar JSON do serviço de análise", e);
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Resposta inválida do serviço de análise de dados.");
        }
    }

    private String chamar(HttpRequest.Builder req) {
        if (!chave.isEmpty()) req.header("X-ETL-Key", chave);
        try {
            HttpResponse<String> resp = http.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) {
                log.error("Serviço de análise respondeu status {}: {}", resp.statusCode(), resp.body());
                HttpStatus status = resp.statusCode() == 422 ? HttpStatus.UNPROCESSABLE_ENTITY : HttpStatus.BAD_GATEWAY;
                throw new ApiException(status, "Não foi possível concluir o processamento da planilha.");
            }
            return resp.body();
        } catch (IOException e) {
            log.error("Falha de conexão com o serviço de análise em {}", uri, e);
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Serviço de análise temporariamente indisponível. Tente novamente em instantes.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "O processamento da planilha foi interrompido.");
        }
    }
}
