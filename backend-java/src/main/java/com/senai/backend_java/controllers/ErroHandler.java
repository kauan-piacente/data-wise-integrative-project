package com.senai.backend_java.controllers;

import java.util.LinkedHashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import com.senai.backend_java.config.ApiException;

/**
 * Tratamento GLOBAL de erros: converte exceções em respostas JSON padronizadas,
 * evitando vazamento de stack traces ou detalhes internos do servidor.
 */
@RestControllerAdvice
public class ErroHandler {
    private static final Logger log = LoggerFactory.getLogger(ErroHandler.class);

    /** Falha do @Valid em um DTO -> HTTP 400 com o primeiro campo inválido. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> tratarErroDto(MethodArgumentNotValidException e) {
        Map<String, String> corpo = new LinkedHashMap<>();
        corpo.put("mensagem", "Dados inválidos");
        var erro = e.getBindingResult().getFieldError();
        if (erro != null) {
            corpo.put("campo", erro.getField());
            corpo.put("erro", erro.getDefaultMessage());
        }
        return ResponseEntity.badRequest().body(corpo);
    }

    /** Falha de validação em parâmetros/listas de controller -> HTTP 400. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Map<String, String>> tratarErroValidacaoMetodo(HandlerMethodValidationException e) {
        return ResponseEntity.badRequest().body(Map.of("mensagem", "Dados inválidos na requisição."));
    }

    /** JSON malformado ou tipo inválido -> HTTP 400. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> tratarJsonInvalido(HttpMessageNotReadableException e) {
        return ResponseEntity.badRequest().body(Map.of("mensagem", "Requisição inválida. Verifique o formato dos dados enviados."));
    }

    /** Parâmetro de rota/query com tipo inválido -> HTTP 400. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> tratarTipoParametro(MethodArgumentTypeMismatchException e) {
        return ResponseEntity.badRequest().body(Map.of("mensagem", "Parâmetro inválido na requisição."));
    }

    /** Conflito de integridade no banco (ex.: chave única) -> HTTP 409. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> tratarConflitoBanco(DataIntegrityViolationException e) {
        log.warn("Conflito de integridade no banco: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("mensagem", "Operação não permitida: registro duplicado ou conflito de dados."));
    }

    /** Acesso negado por permissão insuficiente -> HTTP 403. */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> tratarAcessoNegado(AccessDeniedException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .body(Map.of("mensagem", "Você não tem permissão para realizar esta ação."));
    }

    /** Regra de negócio violada (lançada nos services) -> HTTP 400. */
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> tratarRegraNegocio(IllegalArgumentException e) {
        Map<String, String> corpo = new LinkedHashMap<>();
        corpo.put("mensagem", "Regra de validação não atendida");
        corpo.put("erro", e.getMessage());
        return ResponseEntity.badRequest().body(corpo);
    }

    /** Erros controlados da API (ApiException) -> status definido pelo service. */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, String>> tratarApiException(ApiException e) {
        Map<String, String> corpo = new LinkedHashMap<>();
        corpo.put("mensagem", e.getMessage());
        return ResponseEntity.status(e.getStatus()).body(corpo);
    }

    /** Catch-all para evitar exposição de detalhes internos em erros 500. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> tratarErroGenerico(Exception e) {
        log.error("Erro interno inesperado", e);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("mensagem", "Erro interno no servidor. Tente novamente em instantes."));
    }
}
