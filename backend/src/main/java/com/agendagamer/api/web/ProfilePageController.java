package com.agendagamer.api.web;

import java.time.LocalDate;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.ui.Model;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.repository.GameRepository;
import com.agendagamer.api.repository.UserRepository;
import com.agendagamer.api.security.EmailFormatValidator;
import com.agendagamer.api.security.NicknameValidator;
import com.agendagamer.api.security.PasswordCryptoService;
import com.agendagamer.api.security.PersonalDataCryptoService;
import com.agendagamer.api.security.PasswordValidator;
import com.agendagamer.api.service.AgePolicy;
import com.agendagamer.api.service.GameService;
import com.agendagamer.api.service.EmailJsService;
import com.agendagamer.api.service.UploadStorageService;

@Controller
public class ProfilePageController {
  private final PageSessionService sessions;
  private final PageViewSupport view;
  private final UserRepository users;
  private final GameRepository games;
  private final GameService gameService;
  private final PasswordCryptoService passwords;
  private final PersonalDataCryptoService personalData;
  private final UploadStorageService uploads;
  private final EmailJsService emailJs;

  public ProfilePageController(PageSessionService sessions, PageViewSupport view,
                               UserRepository users, GameRepository games, GameService gameService,
                               PasswordCryptoService passwords, PersonalDataCryptoService personalData,
                               UploadStorageService uploads, EmailJsService emailJs) {
    this.sessions = sessions;
    this.view = view;
    this.users = users;
    this.games = games;
    this.gameService = gameService;
    this.passwords = passwords;
    this.personalData = personalData;
    this.uploads = uploads;
    this.emailJs = emailJs;
  }

  @GetMapping("/perfil")
  public String profile(HttpSession session, Model model) {
    User user = sessions.require(session);
    model.addAttribute("usuario", user);
    Map<String,Object> profile = view.profile(user);
    model.addAttribute("perfil", profile);
    boolean emailSendFailed = Boolean.TRUE.equals(model.asMap().get("emailEnvioFalhou"));
    model.addAttribute("emailVerificacaoConfigurada", emailJs.isVerificationConfigured());
    model.addAttribute("emailEnvioFalhou", emailSendFailed);
    // O token fica exclusivamente no banco/servidor; nunca é enviado ao HTML do perfil.
    if ("Player".equals(user.type())) {
      model.addAttribute("totalFollows", games.followedGameCount(user.id()));
    }
    if ("ResponsavelJogo".equals(user.type())) {
      model.addAttribute("totalJogos", games.ownedGameCount(user.id()));
    }
    return "player/perfil";
  }

  @PostMapping("/perfil/editar")
  public String updateProfile(@RequestParam String nome,
                              @RequestParam String email,
                              @RequestParam String senhaAtual,
                              HttpSession session, RedirectAttributes redirect) {
    try {
      User user = sessions.require(session);
      if (nome == null || nome.isBlank() || email == null || email.isBlank() || senhaAtual == null || senhaAtual.isBlank()) {
        throw new IllegalArgumentException("Preencha nome, e-mail e senha atual.");
      }
      String table = PageViewSupport.table(user.type());
      String pk = PageViewSupport.pk(user.type());
      Map<String,Object> row = users.findById(table, pk, user.id());
      if (row == null) throw new IllegalArgumentException("Conta não encontrada.");

      String normalizedName = nome.strip().replaceAll("(?U)\\s+", " ");
      String savedName = value(row.get("nome"));
      String normalizedSavedName = savedName == null ? "" : savedName.strip().replaceAll("(?U)\\s+", " ");
      // Não bloqueia a troca de e-mail por causa de um nome legado que já estava salvo.
      if (!normalizedName.equals(normalizedSavedName) && !NicknameValidator.isValidFullName(normalizedName)) {
        throw new IllegalArgumentException("Informe seu nome completo, com nome e sobrenome, usando letras e separadores válidos.");
      }
      PasswordCryptoService.Verification verification = passwords.verify(senhaAtual, String.valueOf(row.get("senha")));
      if (!verification.valid()) throw new IllegalArgumentException("Senha atual incorreta.");

      String normalizedEmail = PersonalDataCryptoService.normalizeEmail(email);
      if (!EmailFormatValidator.isValid(normalizedEmail)) {
        throw new IllegalArgumentException("Informe um e-mail em formato válido.");
      }
      ensureEmailAvailable(normalizedEmail, table, user.id());
      String currentEmail = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(value(row.get("email"))));
      if (!normalizedEmail.equals(currentEmail)) {
        String token = UUID.randomUUID().toString();
        users.updateProfileAndRequireEmailVerification(table, pk, user.id(), normalizedName,
            personalData.encrypt(normalizedEmail), token);
        sessions.refreshProfile(session, normalizedName, normalizedEmail);
        boolean sent = emailJs.sendVerificationEmail(normalizedEmail, normalizedName, token);
        if (sent) {
          redirect.addFlashAttribute("mensagem", "E-mail alterado. Enviamos o código de confirmação para o novo endereço.");
        } else {
          redirect.addFlashAttribute("emailEnvioFalhou", true);
          redirect.addFlashAttribute("mensagem", emailJs.isVerificationConfigured()
              ? "E-mail alterado, mas não conseguimos enviar a confirmação. Tente solicitar um novo envio em Verificação de e-mail."
              : "E-mail alterado, mas o envio de confirmação ainda não está configurado. O código não será exibido na página.");
        }
        return "redirect:/perfil#confirmar-email";
      }
      users.updateProfile(table, pk, user.id(), normalizedName, personalData.encrypt(normalizedEmail));
      sessions.refreshProfile(session, normalizedName, normalizedEmail);
      redirect.addFlashAttribute("mensagem", "Perfil atualizado.");
    } catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return "redirect:/perfil";
  }

  @PostMapping("/perfil/senha")
  public String changePassword(@RequestParam String senhaAtual,
                              @RequestParam String novaSenha,
                              @RequestParam String confirmacaoSenha,
                              HttpSession session, RedirectAttributes redirect) {
    try {
      User user = sessions.require(session);
      if (senhaAtual == null || senhaAtual.isBlank() || novaSenha == null || novaSenha.isBlank()
          || confirmacaoSenha == null || confirmacaoSenha.isBlank()) {
        throw new IllegalArgumentException("Preencha a senha atual, a nova senha e a confirmação.");
      }
      String table = PageViewSupport.table(user.type());
      String pk = PageViewSupport.pk(user.type());
      Map<String,Object> row = users.findById(table, pk, user.id());
      if (row == null) throw new IllegalArgumentException("Conta não encontrada.");
      PasswordCryptoService.Verification verification = passwords.verify(senhaAtual, String.valueOf(row.get("senha")));
      if (!verification.valid()) throw new IllegalArgumentException("Senha atual incorreta.");
      if (!PasswordValidator.isValid(novaSenha)) {
        throw new IllegalArgumentException("A nova senha precisa ter pelo menos 8 caracteres, uma letra maiúscula e um caractere especial.");
      }
      if (!PasswordValidator.confirmationMatches(novaSenha, confirmacaoSenha)) {
        throw new IllegalArgumentException("A confirmação da nova senha não corresponde.");
      }
      if (passwords.verify(novaSenha, String.valueOf(row.get("senha"))).valid()) {
        throw new IllegalArgumentException("A nova senha deve ser diferente da senha atual.");
      }
      users.updatePasswordById(table, pk, user.id(), passwords.encrypt(novaSenha));
      redirect.addFlashAttribute("mensagem", "Senha alterada com sucesso.");
    } catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return "redirect:/perfil";
  }

  @GetMapping("/perfil/verificar-email")
  public String verifyEmailPage(HttpSession session) {
    sessions.require(session);
    return "redirect:/perfil#confirmar-email";
  }

  @PostMapping("/perfil/verificar-email")
  public String verifyChangedEmail(@RequestParam String token, HttpSession session,
                                   RedirectAttributes redirect) {
    try {
      User user = sessions.require(session);
      if (token == null || token.isBlank()) throw new IllegalArgumentException("Informe o código de verificação.");
      int changed = users.verifyEmailForUser(PageViewSupport.table(user.type()),
          PageViewSupport.pk(user.type()), user.id(), token.trim());
      if (changed == 0) throw new IllegalArgumentException("Código inválido ou expirado. Gere um novo código.");
      redirect.addFlashAttribute("mensagem", "Novo e-mail confirmado com sucesso.");
      Map<String,Object> updatedProfile = view.profile(user);
      if (PageViewSupport.truthy(updatedProfile.get("primeiroLogin"))) {
        return "redirect:/chave-recuperacao";
      }
      return "redirect:/perfil";
    } catch (RuntimeException exception) {
      redirect.addFlashAttribute("erro", message(exception));
      return "redirect:/perfil#confirmar-email";
    }
  }

  @PostMapping("/perfil/verificar-email/reenviar")
  public String resendEmailVerification(HttpSession session, RedirectAttributes redirect) {
    try {
      User user = sessions.require(session);
      Map<String,Object> profile = view.profile(user);
      if (PageViewSupport.truthy(profile.get("emailVerificado"))) return "redirect:/perfil";
      String token = UUID.randomUUID().toString();
      users.issueEmailVerification(PageViewSupport.table(user.type()), PageViewSupport.pk(user.type()),
          user.id(), token);
      boolean sent = emailJs.sendVerificationEmail(
          String.valueOf(profile.get("email")), String.valueOf(profile.get("nome")), token);
      if (sent) {
        redirect.addFlashAttribute("emailEnvioFalhou", false);
        redirect.addFlashAttribute("mensagem", "Enviamos um novo código de verificação para seu e-mail.");
      } else {
        redirect.addFlashAttribute("emailEnvioFalhou", true);
        redirect.addFlashAttribute("mensagem", emailJs.isVerificationConfigured()
            ? "Não conseguimos enviar o novo código. Tente novamente mais tarde. O código não será exibido na página."
            : "O envio externo ainda não está configurado. O código não será exibido na página.");
      }
    } catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return "redirect:/perfil#confirmar-email";
  }

  @PostMapping("/perfil/foto")
  public String updatePhoto(@RequestParam("arquivo") MultipartFile file,
                            @RequestParam String senhaAtual,
                            HttpSession session, RedirectAttributes redirect) {
    String newImage = null;
    try {
      User user = sessions.require(session);
      if (file == null || file.isEmpty()) throw new IllegalArgumentException("Escolha uma imagem JPG ou PNG.");
      String table = PageViewSupport.table(user.type());
      String pk = PageViewSupport.pk(user.type());
      Map<String,Object> row = users.findById(table, pk, user.id());
      if (row == null) throw new IllegalArgumentException("Conta não encontrada.");
      PasswordCryptoService.Verification verification = passwords.verify(senhaAtual, String.valueOf(row.get("senha")));
      if (!verification.valid()) throw new IllegalArgumentException("Senha atual incorreta.");
      String oldImage = String.valueOf(row.get("imagem"));
      newImage = uploads.store(file, Set.of(".jpg", ".jpeg", ".png"));
      int changed = users.updateImage(table, pk, user.id(), newImage);
      if (changed == 0) throw new IllegalArgumentException("Não foi possível atualizar a foto do perfil.");
      if (oldImage != null && !oldImage.equals(newImage)) {
        try { uploads.delete(oldImage); } catch (RuntimeException ignored) { /* A nova foto já foi salva; a limpeza pode ser repetida depois. */ }
      }
      redirect.addFlashAttribute("mensagem", "Foto de perfil atualizada.");
    } catch (RuntimeException exception) {
      if (newImage != null) uploads.delete(newImage);
      redirect.addFlashAttribute("erro", message(exception));
    }
    return "redirect:/perfil";
  }

  @PostMapping("/perfil/preferencias")
  public String preferences(@RequestParam(required = false) Boolean visualizarTodosJogos,
                            @RequestParam(required = false) Boolean notificacoesApp,
                            @RequestParam(required = false) Boolean notificacoesEmail,
                            @RequestParam(required = false) String retorno,
                            HttpSession session, RedirectAttributes redirect) {
    try {
      User user = sessions.require(session);
      users.updatePreferences(PageViewSupport.table(user.type()), PageViewSupport.pk(user.type()), user.id(),
          visualizarTodosJogos, notificacoesApp, notificacoesEmail);
      redirect.addFlashAttribute("mensagem", "Preferências salvas.");
    } catch (RuntimeException exception) { redirect.addFlashAttribute("erro", message(exception)); }
    return preferenceRedirect(retorno);
  }

  private static String preferenceRedirect(String target) {
    if (target == null || target.isBlank() || target.equals("/perfil")) return "redirect:/perfil";
    if (target.equals("/agenda") || target.equals("/jogos") || target.equals("/meus-follows") || target.equals("/noticias")) return "redirect:" + target;
    if (target.matches("/jogos/\\d+")) return "redirect:" + target;
    return "redirect:/perfil";
  }

  @GetMapping("/perfil/publico/{tipo}/{id}")
  public String publicProfile(@PathVariable String tipo, @PathVariable int id,
                              HttpSession session, Model model) {
    User current = sessions.current(session);
    String table = switch (tipo.toLowerCase()) {
      case "player" -> "Player";
      case "responsavel", "dev", "responsaveljogo" -> "ResponsavelJogo";
      case "administrador", "admin" -> "Administrador";
      default -> throw new IllegalArgumentException("Tipo de perfil inválido.");
    };
    Map<String,Object> row = users.findPublicProfile(table, id);
    if (row == null || !"ativo".equals(String.valueOf(row.get("estado")))) {
      throw new IllegalArgumentException("Perfil não encontrado.");
    }
    String birth = personalData.decrypt(value(row.get("dataNascimento")));
    model.addAttribute("usuario", current);
    String back = current == null ? "/agenda" : switch (current.type()) {
      case "Administrador" -> "/administrador/moderacao";
      case "ResponsavelJogo" -> "/responsavel/meus-jogos";
      default -> "/agenda";
    };
    model.addAttribute("voltarPara", back);
    List<Map<String,Object>> ownerGames = "ResponsavelJogo".equals(table)
        ? gameService.all(current).stream()
            .filter(game -> String.valueOf(game.get("idResponsavelJogo")).equals(String.valueOf(id)))
            .toList() : List.of();
    model.addAttribute("jogosResponsavel", view.prepareGames(ownerGames, current));
    model.addAttribute("publico", Map.of(
        "id", id,
        "tipo", table,
        "nome", row.get("nome"),
        "nickName", row.get("nickName"),
        "imagem", PageViewSupport.image(row.get("imagem"), "/assets/icons/player-default-v2.png"),
        "emailVerificado", PageViewSupport.truthy(row.get("emailVerificado")),
        "faixaEtaria", birth == null || birth.isBlank() ? "Não informada" : AgePolicy.ageBand(LocalDate.parse(birth)),
        "totalFollows", "Player".equals(table) ? games.followedGameCount(id) : 0,
        "totalJogos", "ResponsavelJogo".equals(table) ? games.ownedGameCount(id) : 0
    ));
    return "player/perfil-publico";
  }

  private void ensureEmailAvailable(String email, String currentTable, int currentId) {
    for (String table : new String[]{"Player", "ResponsavelJogo", "Administrador"}) {
      String pk = PageViewSupport.pk(table);
      for (Map<String,Object> row : users.findAll(table)) {
        int id = ((Number) row.get(pk)).intValue();
        boolean same = currentTable.equals(table) && currentId == id;
        String saved = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(value(row.get("email"))));
        if (!same && email.equals(saved)) throw new IllegalArgumentException("Este e-mail já está em uso.");
        String company = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(value(row.get("emailEmpresarial"))));
        if (!company.isBlank() && email.equals(company)) throw new IllegalArgumentException("Este e-mail já está cadastrado como e-mail empresarial.");
      }
    }
  }

  private static String value(Object value) { return value == null ? null : value.toString(); }
  private static String message(RuntimeException exception) {
    if (exception instanceof org.springframework.web.server.ResponseStatusException status && status.getReason() != null) return status.getReason();
    return exception.getMessage() == null ? "Não foi possível concluir a operação." : exception.getMessage();
  }
}
