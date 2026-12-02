package com.senai.backend_java.security;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.senai.backend_java.models.StatusUsuario;
import com.senai.backend_java.models.Usuario;
import com.senai.backend_java.repositories.UsuarioRepository;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Roda uma vez por requisição: lê o header "Authorization: Bearer &lt;token&gt;",
 * valida o JWT e, se estiver tudo certo, registra o usuário no SecurityContext
 * com a role "ROLE_USER" ou "ROLE_ADMIN". Sem token válido a requisição segue
 * anônima, e o SecurityConfig responde 401 nas rotas protegidas.
 */
@Component 
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwt;
    private final UsuarioRepository repository;

    public JwtAuthenticationFilter(JwtService jwt, UsuarioRepository repository) {
        this.jwt = jwt;
        this.repository = repository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String cabecalho = request.getHeader("Authorization");
        if (cabecalho != null && cabecalho.startsWith("Bearer ")) {
            String token = cabecalho.substring(7);
            try {
                Claims claims = jwt.extrairClaimsValidadas(token); // Verifica assinatura e expiração.
                Number uid = claims.get("uid", Number.class);
                Usuario usuario = uid != null
                        ? repository.findById(uid.longValue()).orElse(null)
                        : repository.findByEmailIgnoreCase(claims.getSubject()).orElse(null);

                Number tv = claims.get("tv", Number.class);
                boolean versaoValida = usuario != null && (tv == null || tv.intValue() == usuario.getTokenVersion());

                // só autentica quem existe, foi aprovado pelo admin e possui versão de token válida
                if (versaoValida && usuario.getStatus() == StatusUsuario.APROVADO) {
                    var autoridades = List.of(new SimpleGrantedAuthority("ROLE_" + usuario.getPerfil().name()));
                    var autenticacao = new UsernamePasswordAuthenticationToken(usuario.getEmail(), null, autoridades);
                    SecurityContextHolder.getContext().setAuthentication(autenticacao);
                }
            } catch (JwtException | IllegalArgumentException ex) {
                // Token inválido: não autentica; SecurityConfig devolverá 401 nas rotas privadas.
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}