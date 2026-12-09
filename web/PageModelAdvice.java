package com.agendagamer.api.web;

import java.util.Map;
import jakarta.servlet.http.HttpSession;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.ModelAndView;
import com.agendagamer.api.config.SessionStore.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@ControllerAdvice(assignableTypes = {
    AuthPageController.class, AgendaPageController.class, GamePageController.class,
    CommunityPageController.class, ProfilePageController.class, ResponsiblePageController.class,
    ModerationPageController.class, ReportPageController.class
})
public class PageModelAdvice {
  private static final Logger log = LoggerFactory.getLogger(PageModelAdvice.class);
  private final PageSessionService sessions;
  private final PageViewSupport view;

  public PageModelAdvice(PageSessionService sessions, PageViewSupport view) {
    this.sessions = sessions;
    this.view = view;
  }

  @ModelAttribute("imagemUsuario")
  public String navbarImage(HttpSession session) {
    User user = sessions.current(session);
    if (user == null) return "/assets/icons/player-default-v2.png";
    Map<String,Object> profile = view.profile(user);
    Object image = profile.get("imagemExibicao");
    return image == null ? "/assets/icons/player-default-v2.png" : image.toString();
  }

  @ModelAttribute("notificacoesAtivas")
  public boolean notificationsEnabled(HttpSession session) {
    User user = sessions.current(session);
    if (user == null || !"Player".equals(user.type())) return false;
    return PageViewSupport.truthy(view.profile(user).get("notificacoesApp"));
  }

  @ModelAttribute("emailVerificado")
  public boolean emailVerified(HttpSession session) {
    User user = sessions.current(session);
    return user == null || PageViewSupport.truthy(view.profile(user).get("emailVerificado"));
  }

  @ExceptionHandler(ResponseStatusException.class)
  public Object pageStatus(ResponseStatusException exception) {
    if (exception.getStatusCode().value() == HttpStatus.UNAUTHORIZED.value()) return "redirect:/login";
    ModelAndView result = new ModelAndView("error");
    result.setStatus(HttpStatus.valueOf(exception.getStatusCode().value()));
    result.addObject("status", exception.getStatusCode().value());
    result.addObject("mensagem", exception.getReason() == null ? "Não foi possível abrir esta página." : exception.getReason());
    return result;
  }

  @ExceptionHandler(MaxUploadSizeExceededException.class)
  public ModelAndView uploadTooLarge(MaxUploadSizeExceededException exception) {
    ModelAndView result = new ModelAndView("error");
    result.setStatus(HttpStatus.PAYLOAD_TOO_LARGE);
    result.addObject("status", HttpStatus.PAYLOAD_TOO_LARGE.value());
    result.addObject("mensagem", "A imagem enviada excede o limite permitido de 10 MB. Escolha um arquivo menor.");
    return result;
  }

  @ExceptionHandler(DataAccessException.class)
  public ModelAndView database(DataAccessException exception) {
    log.error("Erro de banco durante uma requisição de página", exception);
    ModelAndView result = new ModelAndView("error");
    result.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
    result.addObject("status", 500);
    result.addObject("mensagem", "Não foi possível acessar o PostgreSQL. Confira a conexão e se as tabelas originais do GSJOGOS estão disponíveis.");
    return result;
  }

  @ExceptionHandler(Exception.class)
  public ModelAndView unexpected(Exception exception) {
    log.error("Erro inesperado durante o processamento de uma página", exception);
    ModelAndView result = new ModelAndView("error");
    result.setStatus(HttpStatus.INTERNAL_SERVER_ERROR);
    result.addObject("status", HttpStatus.INTERNAL_SERVER_ERROR.value());
    result.addObject("mensagem", "Ocorreu um erro inesperado ao processar esta operação. O detalhe técnico foi registrado no log do servidor.");
    return result;
  }
}
