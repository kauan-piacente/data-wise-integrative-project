package com.senai.backend_java.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.senai.backend_java.models.TokenRecuperacaoSenha;

public interface TokenRecuperacaoSenhaRepository extends JpaRepository<TokenRecuperacaoSenha, Long> {
    Optional<TokenRecuperacaoSenha> findTopByUsuarioIdAndUsadoFalseOrderByCriadoEmDesc(Long usuarioId);
    List<TokenRecuperacaoSenha> findByUsuarioIdAndUsadoFalse(Long usuarioId);

    @Modifying
    @Query("UPDATE TokenRecuperacaoSenha t SET t.usado = true WHERE t.id = :id AND t.usado = false")
    int marcarComoUsadoSeDisponivel(@Param("id") Long id);
}
