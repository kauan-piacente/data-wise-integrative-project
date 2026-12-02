package com.senai.backend_java.controllers;

import java.security.Principal;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.senai.backend_java.dto.AtualizarPerfilRequest;
import com.senai.backend_java.dto.CadastroRequest;
import com.senai.backend_java.dto.LoginRequest;
import com.senai.backend_java.dto.LoginResponse;
import com.senai.backend_java.dto.RedefinirSenhaRequest;
import com.senai.backend_java.dto.SolicitarRecuperacaoRequest;
import com.senai.backend_java.dto.UsuarioResponse;
import com.senai.backend_java.services.AuthService;
import com.senai.backend_java.services.UsuarioService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api")
public class AuthController {
  private final AuthService service;
  private final UsuarioService usuarioService;

  public AuthController(AuthService service, UsuarioService usuarioService){
    this.service = service;
    this.usuarioService = usuarioService;
  }

  @PostMapping("/auth/cadastro")
  @ResponseStatus(HttpStatus.CREATED)
  public UsuarioResponse cadastrar(@Valid @RequestBody CadastroRequest dados){
    return service.cadastrar(dados); // Controller delega a regra ao Service
  }

  @PostMapping("/auth/login")
  public LoginResponse login(@Valid @RequestBody LoginRequest dados){
    return service.entrar(dados);
  }

  @PostMapping("/auth/esqueci-senha")
  public Map<String, Object> esqueciSenha(@Valid @RequestBody SolicitarRecuperacaoRequest dados){
    return service.solicitarRecuperacao(dados.email());
  }

  @PostMapping("/auth/redefinir-senha")
  public Map<String, String> redefinirSenha(@Valid @RequestBody RedefinirSenhaRequest dados){
    return service.redefinirSenha(dados);
  }

  @GetMapping("/auth/me")
  public UsuarioResponse me(Authentication authentication){
    return UsuarioResponse.de(usuarioService.atual(authentication));
  }

  @PutMapping("/auth/me")
  public LoginResponse atualizarMe(Principal principal, @Valid @RequestBody AtualizarPerfilRequest dados){
    return service.atualizarPerfil(principal.getName(), dados);
  }

  @GetMapping("/saude")
  public Map<String, String> saude() { return Map.of("status", "ok"); }
}
