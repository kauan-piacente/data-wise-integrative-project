package com.senai.backend_java.controllers;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.senai.backend_java.dto.UploadDTO.EnvioValidadasRequest;
import com.senai.backend_java.services.UploadService;
import com.senai.backend_java.services.UsuarioService;

@RestController
@RequestMapping("/api/uploads")
public class UploadController {
  private final UploadService service;
  private final UsuarioService usuarioService;

  public UploadController(UploadService service, UsuarioService usuarioService) {
    this.service = service;
    this.usuarioService = usuarioService;
  }

  @PostMapping("/validadas")
  @ResponseStatus(HttpStatus.CREATED)
  public Map<String, Object> enviarValidadas(@RequestBody EnvioValidadasRequest pedido) {
    return service.receberValidadas(pedido);
  }

  @GetMapping("/lotes")
  public List<Map<String, Object>> listarLotes(Authentication authentication) {
    return service.listarLotes(usuarioService.atual(authentication));
  }

  @GetMapping("/ultimo")
  public Map<String, Object> buscarUltimo(Authentication authentication) {
    return service.buscarEstatisticaLote(null, usuarioService.atual(authentication));
  }

  @GetMapping("/{id}")
  public Map<String, Object> buscarPorId(@PathVariable Long id, Authentication authentication) {
    return service.buscarEstatisticaLote(id, usuarioService.atual(authentication));
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void remover(@PathVariable Long id, Authentication authentication) {
    service.removerLote(id, usuarioService.atual(authentication));
  }
}
