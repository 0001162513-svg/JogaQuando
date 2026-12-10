package com.agendagamer.api.web;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.dto.AuthDtos;
import com.agendagamer.api.repository.UserRepository;
import com.agendagamer.api.service.AuthService;
import com.agendagamer.api.service.GameService;
import com.agendagamer.api.service.AgePolicy;
import com.agendagamer.api.service.EmailJsService;

@Controller
public class AuthPageController {
  private static final String VERIFY_TOKEN = "jogaquandoVerifyToken";
  private static final String VERIFY_EMAIL = "jogaquandoVerifyEmail";
  private static final String VERIFY_EMAIL_SENT = "jogaQuandoVerificationEmailSent";
  private static final String RECOVERY_EMAIL_SENT = "jogaQuandoRecoveryEmailSent";
  private static final String RECOVERY_EMAIL_ATTEMPTED = "jogaQuandoRecoveryEmailAttempted";
  private static final String PASSWORD_RECOVERY_EMAIL = "jogaQuandoPasswordRecoveryEmail";
  private static final String PASSWORD_RECOVERY_TOKEN_STEP = "jogaQuandoPasswordRecoveryTokenStep";
  private static final Logger log = LoggerFactory.getLogger(AuthPageController.class);
  private final AuthService auth;
  private final PageSessionService pageSessions;
  private final PageViewSupport viewSupport;
  private final UserRepository users;
  private final GameService games;
  private final EmailJsService emailJs;

  public AuthPageController(AuthService auth, PageSessionService pageSessions,
                            PageViewSupport viewSupport, UserRepository users, GameService games,
                            EmailJsService emailJs) {
    this.auth = auth;
    this.pageSessions = pageSessions;
    this.viewSupport = viewSupport;
    this.users = users;
    this.games = games;
    this.emailJs = emailJs;
  }

  @GetMapping("/")
  public String root(HttpSession session) {
    SessionStore.User user = pageSessions.current(session);
    if (user == null) return "redirect:/login";
    return homeRedirect(user);
  }

  @GetMapping("/login")
  public String login(HttpSession session, Model model) {
    SessionStore.User current = pageSessions.current(session);
    if (current != null) return homeRedirect(current);
    LocalDate today = AgePolicy.today();
    LocalDate sunday = today.plusDays(7 - today.getDayOfWeek().getValue());
    try {
      List<Map<String,Object>> preview = games.all(null).stream().filter(game -> {
        Object raw = game.get("dataLancamento");
        LocalDate date = null;
        try { date = raw instanceof java.sql.Date d ? d.toLocalDate() : LocalDate.parse(raw.toString().substring(0, 10)); }
        catch (RuntimeException ignored) { }
        return date != null && !date.isBefore(today) && !date.isAfter(sunday);
      }).limit(4).toList();
      model.addAttribute("previsaoSemana", viewSupport.prepareGames(preview, null));
    } catch (RuntimeException ignored) {
      model.addAttribute("previsaoSemana", List.of());
    }
    return "auth/login";
  }

  @PostMapping("/login")
  public String doLogin(@RequestParam String email,
                        @RequestParam String senha,
                        HttpServletRequest request,
                        RedirectAttributes redirect) {
    try {
      var result = auth.login(new AuthDtos.LoginRequest(email, senha));
      String token = String.valueOf(result.get("token"));
      HttpSession previous = request.getSession(false);
      if (previous != null) previous.invalidate();
      request.getSession(true).setAttribute(PageSessionService.TOKEN_SESSION_KEY, token);
      SessionStore.User user = (SessionStore.User) result.get("usuario");
      if (Boolean.TRUE.equals(viewSupport.profile(user).get("primeiroLogin"))) {
        return "redirect:/chave-recuperacao";
      }
      return homeRedirect(user);
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/login";
    }
  }

  @GetMapping("/cadastro")
  public String signup(@RequestParam(defaultValue = "player") String tipo, Model model) {
    model.addAttribute("tipoCadastro", "responsavel".equalsIgnoreCase(tipo) ? "responsavel" : "player");
    model.addAttribute("minNascimento", AgePolicy.minimumBirthDate().toString());
    model.addAttribute("maxNascimento", AgePolicy.maximumBirthDate().toString());
    return "auth/cadastro";
  }

  @PostMapping("/cadastro")
  public String register(@RequestParam String tipo,
                         @RequestParam String nome,
                         @RequestParam String nickName,
                         @RequestParam String cpf,
                         @RequestParam String dataNascimento,
                         @RequestParam String email,
                         @RequestParam String senha,
                         @RequestParam String confirmacaoSenha,
                         @RequestParam(required = false) String distribuidora,
                         @RequestParam(required = false) String cnpj,
                         @RequestParam(required = false) String emailEmpresarial,
                         @RequestParam(required = false) Boolean souDesenvolvedorIndie,
                         @RequestParam(defaultValue = "false") boolean termos,
                         HttpSession session,
                         RedirectAttributes redirect) {
    try {
      if (!termos) throw new IllegalArgumentException("É necessário aceitar os Termos de Uso para criar uma conta.");
      Map<String,String> result;
      if ("player".equalsIgnoreCase(tipo)) {
        result = auth.registerPlayer(new AuthDtos.PlayerRegistration(nome, nickName, cpf,
            dataNascimento, email, senha, confirmacaoSenha));
      } else if ("responsavel".equalsIgnoreCase(tipo)) {
        result = auth.registerResponsible(new AuthDtos.ResponsibleRegistration(nome, nickName,
            distribuidora, cpf, cnpj, dataNascimento, email, emailEmpresarial,
            senha, confirmacaoSenha, souDesenvolvedorIndie));
      } else {
        throw new IllegalArgumentException("Selecione Player ou Responsável de jogo.");
      }

      boolean emailSent = Boolean.parseBoolean(result.get("emailEnviado"));
      if (!emailSent) {
        // O cadastro foi concluído, mas o token nunca é exibido na tela nem entregue ao navegador.
        session.removeAttribute(VERIFY_TOKEN);
        session.removeAttribute(VERIFY_EMAIL);
        session.removeAttribute(VERIFY_EMAIL_SENT);
        redirect.addFlashAttribute("mensagem",
            "Cadastro realizado, mas não conseguimos enviar o e-mail de confirmação. " +
            "Entre com sua conta e solicite um novo envio em Meu perfil > Verificação de e-mail.");
        return "redirect:/login";
      }

      session.setAttribute(VERIFY_TOKEN, result.get("tokenVerificacao"));
      session.setAttribute(VERIFY_EMAIL, email);
      session.setAttribute(VERIFY_EMAIL_SENT, true);
      return "redirect:/verificar-email";
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/cadastro?tipo=" + ("responsavel".equalsIgnoreCase(tipo) ? "responsavel" : "player");
    }
  }

  @GetMapping("/verificar-email")
  public String verification(HttpSession session, Model model) {
    // Tokens de um cadastro recém-enviado têm prioridade sobre a conta já conectada.
    Object registrationToken = session.getAttribute(VERIFY_TOKEN);
    Object registrationEmail = session.getAttribute(VERIFY_EMAIL);
    if (registrationToken != null || registrationEmail != null) {
      boolean emailSent = Boolean.TRUE.equals(session.getAttribute(VERIFY_EMAIL_SENT));
      model.addAttribute("email", registrationEmail);
      model.addAttribute("emailEnviado", emailSent);
      // O código permanece somente no servidor; ele nunca é enviado ao modelo HTML.
      model.addAttribute("token", null);
      return "auth/verificar-email";
    }

    SessionStore.User current = pageSessions.current(session);
    if (current != null) {
      Map<String,Object> profile = viewSupport.profile(current);
      // Para contas já autenticadas, a confirmação do endereço fica centralizada em Meu perfil.
      // Evita exibir o token em uma página pública/separada fora do fluxo definido para o perfil.
      return PageViewSupport.truthy(profile.get("emailVerificado"))
          ? "redirect:/perfil" : "redirect:/perfil#confirmar-email";
    }

    model.addAttribute("email", null);
    model.addAttribute("emailEnviado", false);
    model.addAttribute("token", null);
    return "auth/verificar-email";
  }

  @PostMapping("/verificar-email")
  public String verify(@RequestParam String token, HttpSession session, RedirectAttributes redirect) {
    try {
      auth.verify(token);
      session.removeAttribute(VERIFY_TOKEN);
      session.removeAttribute(VERIFY_EMAIL);
      session.removeAttribute(VERIFY_EMAIL_SENT);
      redirect.addFlashAttribute("mensagem", "E-mail confirmado. Agora você pode entrar no JogaQuando.");
      return "redirect:/login";
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/verificar-email";
    }
  }

  @GetMapping("/recuperar-senha")
  public String recovery(@RequestParam(name = "metodo", defaultValue = "chave") String metodo,
                         HttpSession session, Model model) {
    boolean emailMethod = "email".equalsIgnoreCase(metodo);
    model.addAttribute("metodoRecuperacao", emailMethod ? "email" : "chave");
    Object requestedEmail = session.getAttribute(PASSWORD_RECOVERY_EMAIL);
    if (requestedEmail instanceof String value && !value.isBlank()) {
      model.addAttribute("emailSolicitado", value);
    }
    boolean tokenStep = Boolean.TRUE.equals(session.getAttribute(PASSWORD_RECOVERY_TOKEN_STEP));
    model.addAttribute("mostrarFormularioToken", emailMethod && tokenStep);
    return "auth/recuperar-senha";
  }

  @PostMapping("/recuperar-senha/email")
  public String requestPasswordResetByEmail(@RequestParam(required = false) String email,
                                            HttpSession session, RedirectAttributes redirect) {
    String diagnosticId = UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    session.setAttribute(PASSWORD_RECOVERY_EMAIL, email == null ? "" : email.trim());
    session.removeAttribute(PASSWORD_RECOVERY_TOKEN_STEP);
    log.info("[{}] Recebida requisição da página de recuperação por e-mail.", diagnosticId);

    try {
      AuthService.RecoveryEmailRequestResult result =
          auth.requestPasswordResetByEmailWithDiagnostics(email, diagnosticId);
      switch (result.status()) {
        case EMAIL_ACCEPTED -> {
          session.setAttribute(PASSWORD_RECOVERY_TOKEN_STEP, true);
          redirect.addFlashAttribute("mensagem",
              "O EmailJS aceitou o envio do token (HTTP "
                  + result.providerHttpStatus()
                  + "). Isso confirma o recebimento da solicitação pelo provedor, não a entrega na caixa postal. "
                  + "Confira entrada e spam. O formulário para informar o token está abaixo. Diagnóstico: "
                  + diagnosticId + ".");
        }
        case ACCOUNT_NOT_ELIGIBLE -> redirect.addFlashAttribute("mensagem",
            "Solicitação processada. Por segurança, não informamos se o endereço possui uma conta ativa e confirmada. "
                + "Se a conta for elegível, o token será enviado. Diagnóstico: " + diagnosticId + ".");
        case EMAIL_NOT_CONFIGURED -> redirect.addFlashAttribute("erro",
            "O envio por e-mail não está configurado no servidor. Verifique no Render estas variáveis: "
                + result.details() + ". Nenhum token foi enviado. Diagnóstico: " + diagnosticId + ".");
        case EMAIL_PROVIDER_REJECTED -> redirect.addFlashAttribute("erro",
            "O EmailJS recusou a solicitação (HTTP " + result.providerHttpStatus()
                + "). Consulte os Render Logs usando o código de diagnóstico abaixo. Diagnóstico: "
                + diagnosticId + ".");
        case EMAIL_PROVIDER_UNAVAILABLE -> redirect.addFlashAttribute("erro",
            "O servidor não conseguiu se comunicar com o EmailJS. Verifique a conexão e os Render Logs. Diagnóstico: "
                + diagnosticId + ".");
        case EMAIL_PROVIDER_INTERRUPTED -> redirect.addFlashAttribute("erro",
            "O envio ao EmailJS foi interrompido pelo servidor. Consulte os Render Logs. Diagnóstico: "
                + diagnosticId + ".");
        case EMAIL_CONFIGURATION_INVALID -> redirect.addFlashAttribute("erro",
            "A configuração do EmailJS contém um valor inválido. Confira os IDs, a URL e as chaves no Render. Diagnóstico: "
                + diagnosticId + ".");
      }
    } catch (RuntimeException exception) {
      log.error("[{}] Falha no fluxo de recuperação por e-mail. Tipo: {}",
          diagnosticId, exception.getClass().getSimpleName(), exception);
      redirect.addFlashAttribute("erro", message(exception) + " Diagnóstico: " + diagnosticId + ".");
    }
    return "redirect:/recuperar-senha?metodo=email";
  }

  @PostMapping("/recuperar-senha/token")
  public String resetPasswordWithEmailToken(@RequestParam String email,
                                            @RequestParam String token,
                                            @RequestParam String novaSenha,
                                            @RequestParam String confirmacaoSenha,
                                            HttpSession session, RedirectAttributes redirect) {
    session.setAttribute(PASSWORD_RECOVERY_EMAIL, email == null ? "" : email.trim());
    try {
      auth.resetWithToken(new AuthDtos.PasswordResetWithToken(
          email, token, novaSenha, confirmacaoSenha));
      session.removeAttribute(PASSWORD_RECOVERY_EMAIL);
      session.removeAttribute(PASSWORD_RECOVERY_TOKEN_STEP);
      redirect.addFlashAttribute("mensagem", "Senha redefinida. Entre com sua nova senha.");
      return "redirect:/login";
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/recuperar-senha?metodo=email&etapa=token";
    }
  }

  @PostMapping("/recuperar-senha")
  public String resetPassword(@RequestParam String email,
                              @RequestParam String chaveRecuperacao,
                              @RequestParam String novaSenha,
                              @RequestParam String confirmacaoSenha,
                              HttpSession session, RedirectAttributes redirect) {
    try {
      auth.reset(new AuthDtos.PasswordReset(email, chaveRecuperacao, novaSenha, confirmacaoSenha));
      session.removeAttribute(PASSWORD_RECOVERY_EMAIL);
      session.removeAttribute(PASSWORD_RECOVERY_TOKEN_STEP);
      redirect.addFlashAttribute("mensagem", "Senha redefinida. Entre com sua nova senha.");
      return "redirect:/login";
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/recuperar-senha";
    }
  }

  @GetMapping("/chave-recuperacao")
  public String recoveryKey(HttpSession session, Model model) {
    SessionStore.User user = pageSessions.require(session);
    var data = viewSupport.profile(user);
    // A chave de recuperação só pode ser enviada ao endereço depois que ele for confirmado.
    if (!PageViewSupport.truthy(data.get("emailVerificado"))) return "redirect:/perfil#confirmar-email";
    if (!Boolean.TRUE.equals(data.get("primeiroLogin"))) return "redirect:/agenda";
    model.addAttribute("usuario", data);
    String recoveryMarker = RECOVERY_EMAIL_SENT + ":" + user.type() + ":" + user.id();
    String attemptMarker = RECOVERY_EMAIL_ATTEMPTED + ":" + user.type() + ":" + user.id();
    boolean recoveryEmailSent = Boolean.TRUE.equals(session.getAttribute(recoveryMarker));
    boolean attempted = Boolean.TRUE.equals(session.getAttribute(attemptMarker));
    if (!attempted && emailJs.isRecoveryConfigured()) {
      recoveryEmailSent = emailJs.sendRecoveryKeyEmail(
          String.valueOf(data.get("email")), String.valueOf(data.get("nome")),
          String.valueOf(data.get("chaveRecuperacao")));
      // Não repetir o envio automaticamente a cada atualização da página se o provedor falhar.
      session.setAttribute(attemptMarker, true);
      session.setAttribute(recoveryMarker, recoveryEmailSent);
    }
    model.addAttribute("chaveEnviadaEmail", recoveryEmailSent);
    return "auth/chave-recuperacao";
  }

  @PostMapping("/chave-recuperacao")
  public String acknowledgeRecoveryKey(HttpSession session, RedirectAttributes redirect) {
    SessionStore.User user = pageSessions.require(session);
    users.markRecoveryKeyDisplayed(PageViewSupport.table(user.type()), PageViewSupport.pk(user.type()), user.id());
    redirect.addFlashAttribute("mensagem", "Chave de recuperação confirmada. Guarde-a em local seguro.");
    return "redirect:/agenda";
  }

  @PostMapping("/logout")
  public String logout(HttpSession session) {
    pageSessions.logout(session);
    return "redirect:/login";
  }

  private static String homeRedirect(SessionStore.User user) {
    return "redirect:" + (user != null && "Administrador".equals(user.type())
        ? "/administrador/moderacao" : "/agenda");
  }

  private static String message(RuntimeException exception) {
    if (exception instanceof org.springframework.web.server.ResponseStatusException status
        && status.getReason() != null) return status.getReason();
    if (exception instanceof org.springframework.dao.DataAccessException) {
      return "Não foi possível acessar o banco de dados. Confira se o script GSJOGOS-MYSQL.sql foi executado.";
    }
    return exception.getMessage() == null ? "Não foi possível concluir a operação." : exception.getMessage();
  }
}
