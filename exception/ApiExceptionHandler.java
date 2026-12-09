package com.agendagamer.api.exception;

import java.util.Map;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.agendagamer.api.controller.AdminController;
import com.agendagamer.api.controller.AuthController;
import com.agendagamer.api.controller.GameController;
import com.agendagamer.api.controller.ProfileController;
import com.agendagamer.api.controller.ResponsibleController;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice(assignableTypes = {AuthController.class, GameController.class, ProfileController.class, AdminController.class, ResponsibleController.class})
public class ApiExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  @ExceptionHandler(ResponseStatusException.class)
  public ResponseEntity<Map<String,String>> status(ResponseStatusException exception) {
    return ResponseEntity.status(exception.getStatusCode()).body(Map.of("erro", exception.getReason() == null ? "Requisição inválida" : exception.getReason()));
  }

  @ExceptionHandler(DataAccessException.class)
  public ResponseEntity<Map<String,String>> database(DataAccessException exception) {
    log.error("Falha de acesso ao banco de dados durante uma requisição da API", exception);
    return ResponseEntity.internalServerError().body(Map.of("erro", "Falha ao acessar o banco de dados. Confira se o banco GSJOGOS foi criado com database/GSJOGOS-POSTGRESQL-UNICO.sql e consulte o console do back-end."));
  }

  // O navegador pode solicitar favicon e arquivos de diagnóstico do DevTools.
  // Quando não existem no projeto, são apenas recursos ausentes (404), não erros internos.
  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<Map<String,String>> resourceNotFound(NoResourceFoundException exception) {
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(Map.of("erro", "Recurso não encontrado."));
  }

  // Rotas protegidas sem Authorization devem responder como não autenticadas (401),
  // e o caminho é registrado para facilitar a identificação da chamada sem token.
  @ExceptionHandler(MissingRequestHeaderException.class)
  public ResponseEntity<Map<String,String>> missingHeader(
      MissingRequestHeaderException exception, HttpServletRequest request) {
    log.warn("Cabeçalho obrigatório '{}' ausente em {} {}", exception.getHeaderName(),
        request.getMethod(), request.getRequestURI());
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
        .body(Map.of("erro", "Autenticação obrigatória. Entre novamente no sistema."));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String,String>> generic(Exception exception) {
    log.error("Erro não tratado durante uma requisição da API", exception);
    return ResponseEntity.internalServerError().body(Map.of("erro", "Erro interno do servidor. Consulte o console do back-end para ver a causa."));
  }
}
