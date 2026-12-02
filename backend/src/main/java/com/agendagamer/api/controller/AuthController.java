package com.agendagamer.api.controller;

import java.util.Map;
import org.springframework.web.bind.annotation.*;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.dto.AuthDtos;
import com.agendagamer.api.service.AuthService;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
  private final AuthService auth;
  private final SessionStore sessions;
  public AuthController(AuthService auth,SessionStore sessions){this.auth=auth;this.sessions=sessions;}
  @PostMapping("/login") public Map<String,Object> login(@RequestBody AuthDtos.LoginRequest request){return auth.login(request);}
  @PostMapping("/logout") public Map<String,String> logout(@RequestHeader(value="Authorization",required=false) String authorization){sessions.remove(token(authorization));return Map.of("mensagem","Sessão encerrada");}
  @PostMapping("/player") public Map<String,String> player(@RequestBody AuthDtos.PlayerRegistration request){return auth.registerPlayer(request);}
  @PostMapping("/responsavel") public Map<String,String> responsible(@RequestBody AuthDtos.ResponsibleRegistration request){return auth.registerResponsible(request);}
  @PostMapping("/verificar-email") public Map<String,String> verify(@RequestBody AuthDtos.TokenRequest request){auth.verify(request.token());return Map.of("mensagem","E-mail verificado");}
  @PostMapping("/recuperacao/redefinir") public Map<String,String> reset(@RequestBody AuthDtos.PasswordReset request){auth.reset(request);return Map.of("mensagem","Senha redefinida");}
  public static String token(String value){return value!=null&&value.startsWith("Bearer ")?value.substring(7):null;}
}
