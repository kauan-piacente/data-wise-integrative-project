package com.senai.backend_java.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limita tentativas repetidas em rotas públicas sensíveis (login, cadastro e recuperação de senha)
 * usando janela deslizante por IP e rota.
 */
@Component
public class RateLimitFilter extends OncePerRequestFilter {
    private static final long JANELA_MS = 60_000L;
    private static final int MAX_REQUISICOES = 15;
    private static final int LIMITE_CHAVES = 10_000;
    private static final Set<String> ROTAS_LIMITADAS = Set.of(
            "/api/auth/login",
            "/api/auth/cadastro",
            "/api/auth/esqueci-senha",
            "/api/auth/redefinir-senha"
    );

    private final ConcurrentHashMap<String, Deque<Long>> historico = new ConcurrentHashMap<>();

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String path = request.getRequestURI();
        if (!"POST".equalsIgnoreCase(request.getMethod()) || !ROTAS_LIMITADAS.contains(path)) {
            chain.doFilter(request, response);
            return;
        }

        long agora = System.currentTimeMillis();
        String chave = extrairIp(request) + "|" + path;
        if (historico.size() > LIMITE_CHAVES) {
            limparAntigos(agora);
        }

        Deque<Long> timestamps = historico.computeIfAbsent(chave, k -> new ArrayDeque<>());
        boolean permitido;
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && agora - timestamps.peekFirst() > JANELA_MS) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= MAX_REQUISICOES) {
                permitido = false;
            } else {
                timestamps.addLast(agora);
                permitido = true;
            }
        }

        if (!permitido) {
            response.setStatus(429);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setContentType("application/json; charset=UTF-8");
            response.getWriter().write("{\"mensagem\":\"Muitas tentativas em sequência. Aguarde um minuto e tente novamente.\"}");
            return;
        }

        chain.doFilter(request, response);
    }

    private void limparAntigos(long agora) {
        historico.entrySet().removeIf(entry -> {
            Deque<Long> q = entry.getValue();
            synchronized (q) {
                while (!q.isEmpty() && agora - q.peekFirst() > JANELA_MS) {
                    q.pollFirst();
                }
                return q.isEmpty();
            }
        });
    }

    private static String extrairIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "desconhecido";
    }
}
