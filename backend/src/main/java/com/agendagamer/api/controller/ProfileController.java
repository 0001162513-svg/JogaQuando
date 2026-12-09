package com.agendagamer.api.controller;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.dto.ProfileDtos;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.repository.GameRepository;
import com.agendagamer.api.repository.UserRepository;
import com.agendagamer.api.security.PasswordCryptoService;
import com.agendagamer.api.security.PersonalDataCryptoService;
import com.agendagamer.api.security.NicknameValidator;
import com.agendagamer.api.security.EmailFormatValidator;
import com.agendagamer.api.service.UploadStorageService;
import com.agendagamer.api.service.EmailJsService;
import com.agendagamer.api.service.AgePolicy;
import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/perfil")
public class ProfileController {
  private final SessionStore sessions;
  private final UserRepository users;
  private final GameRepository games;
  private final PasswordCryptoService passwords;
  private final PersonalDataCryptoService personalData;
  private final UploadStorageService uploads;
  private final EmailJsService emailJs;

  public ProfileController(SessionStore sessions, UserRepository users, GameRepository games,
                           PasswordCryptoService passwords, PersonalDataCryptoService personalData,
                           UploadStorageService uploads, EmailJsService emailJs) {
    this.sessions = sessions;
    this.users = users;
    this.games = games;
    this.passwords = passwords;
    this.personalData = personalData;
    this.uploads = uploads;
    this.emailJs = emailJs;
  }

  @GetMapping
  public Map<String,Object> get(@RequestHeader("Authorization") String authorization) {
    SessionStore.User user = required(authorization);
    String table = table(user.type()), pk = pk(user.type());
    Map<String,Object> row = users.findById(table, pk, user.id());
    if (row == null) throw ApiException.unauthorized("Sessão inválida");

    Map<String,Object> result = new HashMap<>();
    result.put("id", user.id());
    result.put("tipo", user.type());
    result.put("nome", row.get("nome"));
    result.put("nickName", row.get("nickName"));
    String profileImage = string(row.get("imagem"));
    if (isDefaultProfileImage(profileImage)) profileImage = "/assets/icons/player-default-v2.png";
    result.put("imagem", profileImage);
    result.put("email", personalData.decrypt(string(row.get("email"))));
    String birthDate = personalData.decrypt(string(row.get("dataNascimento")));
    result.put("dataNascimento", birthDate);
    result.put("faixaEtaria", birthDate == null || birthDate.isBlank()
        ? "Não informada" : AgePolicy.ageBand(LocalDate.parse(birthDate)));
    result.put("visualizarTodosJogos", row.get("visualizarTodosJogos"));
    result.put("notificacoesApp", row.get("notificacoesApp"));
    result.put("notificacoesEmail", row.get("notificacoesEmail"));

    boolean verified = truthy(row.get("emailVerificado"));
    boolean keyDisplayed = truthy(row.get("chaveRecuperacaoExibida"));
    result.put("emailVerificado", verified);
    result.put("primeiroLogin", verified && !keyDisplayed);
    if (verified && !keyDisplayed) result.put("chaveRecuperacao", row.get("chaveRecuperacao"));
    if (user.type().equals("Player")) {
      result.put("jogosSeguidos", games.followedGameIds(user.id()));
      result.put("reacoesJogos", games.gameReactions(user.id()));
    }
    return result;
  }

  @GetMapping("/publico/{tipo}/{id}")
  public Map<String,Object> publicProfile(@PathVariable String tipo,@PathVariable int id) {
    String userTable = switch (tipo.toLowerCase()) {
      case "player" -> "Player";
      case "responsavel", "dev", "responsaveljogo" -> "ResponsavelJogo";
      case "administrador", "admin" -> "Administrador";
      default -> throw ApiException.badRequest("Tipo de perfil inválido");
    };
    Map<String,Object> row=users.findPublicProfile(userTable,id);
    if(row==null || !"ativo".equals(String.valueOf(row.get("estado")))) {
      throw new ApiException(org.springframework.http.HttpStatus.NOT_FOUND,"Perfil não encontrado");
    }
    String birthDate=personalData.decrypt(string(row.get("dataNascimento")));
    LocalDate birth=birthDate==null||birthDate.isBlank()?null:LocalDate.parse(birthDate);
    Map<String,Object> result=new HashMap<>();
    result.put("id",id);
    result.put("tipo",userTable);
    result.put("nome",row.get("nome"));
    result.put("nickName",row.get("nickName"));
    String image=string(row.get("imagem"));
    if(isDefaultProfileImage(image)) image="/assets/icons/player-default-v2.png";
    result.put("imagem",image);
    result.put("emailVerificado",truthy(row.get("emailVerificado")));
    result.put("faixaEtaria",birth==null?"Não informada":AgePolicy.ageBand(birth));
    result.put("jogosSeguidos",userTable.equals("Player")?games.followedGameCount(id):0);
    result.put("jogosCadastrados",userTable.equals("ResponsavelJogo")?games.ownedGameCount(id):0);
    return result;
  }

  @PatchMapping
  public Map<String,String> update(@RequestHeader("Authorization") String authorization,
                                   @RequestBody ProfileDtos.ProfileUpdate request) {
    SessionStore.User user = required(authorization);
    if (request.nome() == null || request.nome().isBlank() || request.email() == null ||
        request.email().isBlank() || request.senhaAtual() == null || request.senhaAtual().isBlank()) {
      throw ApiException.badRequest("Preencha nome, e-mail e senha atual");
    }
    String table = table(user.type()), pk = pk(user.type());
    Map<String,Object> row = users.findById(table, pk, user.id());
    if (row == null) throw ApiException.unauthorized("Conta não encontrada");

    String normalizedName = request.nome().strip().replaceAll("(?U)\\s+", " ");
    String savedName = string(row.get("nome"));
    String normalizedSavedName = savedName == null ? "" : savedName.strip().replaceAll("(?U)\\s+", " ");
    // Não bloqueia a troca de e-mail por causa de um nome legado que já estava salvo.
    if (!normalizedName.equals(normalizedSavedName) && !NicknameValidator.isValidFullName(normalizedName)) {
      throw ApiException.badRequest("Informe seu nome completo, com nome e sobrenome, usando letras e separadores válidos.");
    }
    PasswordCryptoService.Verification verification = passwords.verify(request.senhaAtual(), String.valueOf(row.get("senha")));
    if (!verification.valid()) throw ApiException.unauthorized("Senha atual incorreta");

    String email = PersonalDataCryptoService.normalizeEmail(request.email());
    if (!EmailFormatValidator.isValid(email)) {
      throw ApiException.badRequest("Informe um endereço de e-mail em formato válido, como voce@email.com.");
    }
    for (String candidate : new String[]{"Player", "ResponsavelJogo", "Administrador"}) {
      String candidatePk = candidate.equals("Player") ? "idPlayer" : candidate.equals("ResponsavelJogo") ? "idResponsavelJogo" : "idAdministrador";
      for (Map<String,Object> existing : users.findAll(candidate)) {
        int existingId = ((Number) existing.get(candidatePk)).intValue();
        boolean sameAccount = candidate.equals(table) && existingId == user.id();
        String savedEmail = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(string(existing.get("email"))));
        if (!sameAccount && email.equals(savedEmail)) throw ApiException.conflict("Este e-mail já está em uso.");
        String businessEmail = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(string(existing.get("emailEmpresarial"))));
        if (!businessEmail.isBlank() && email.equals(businessEmail)) {
          throw ApiException.conflict("Este e-mail já está cadastrado como e-mail empresarial.");
        }
      }
    }

    String currentEmail = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(string(row.get("email"))));
    if (!email.equals(currentEmail)) {
      String verificationToken = UUID.randomUUID().toString();
      users.updateProfileAndRequireEmailVerification(table, pk, user.id(), normalizedName,
          personalData.encrypt(email), verificationToken);
      boolean emailSent = emailJs.sendVerificationEmail(email, normalizedName, verificationToken);
      sessions.removeUser(user.type(), user.id());
      return Map.of(
          "mensagem", emailSent
              ? "E-mail alterado. Enviamos o código de confirmação para o novo endereço."
              : "E-mail alterado, mas não foi possível enviar a confirmação. Entre novamente e solicite novo envio em Meu perfil.",
          "emailEnviado", Boolean.toString(emailSent));
    }
    users.updateProfile(table, pk, user.id(), normalizedName, personalData.encrypt(email));
    return Map.of("mensagem", "Perfil atualizado");
  }


  @PostMapping("/verificar-email/reenviar")
  public Map<String,String> resendEmailVerification(@RequestHeader("Authorization") String authorization) {
    SessionStore.User user = required(authorization);
    String table = table(user.type()), pk = pk(user.type());
    Map<String,Object> row = users.findById(table, pk, user.id());
    if (row == null) throw ApiException.unauthorized("Conta não encontrada");
    if (truthy(row.get("emailVerificado"))) {
      return Map.of("mensagem", "Este endereço de e-mail já está confirmado.", "emailEnviado", "true");
    }
    String token = UUID.randomUUID().toString();
    users.issueEmailVerification(table, pk, user.id(), token);
    String email = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(string(row.get("email"))));
    boolean sent = emailJs.sendVerificationEmail(email, string(row.get("nome")), token);
    return Map.of(
        "mensagem", sent
            ? "Enviamos um novo código de confirmação para seu e-mail."
            : "Não foi possível enviar o código neste momento. Tente novamente mais tarde.",
        "emailEnviado", Boolean.toString(sent));
  }

  @PostMapping(value = "/imagem", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public Map<String,String> updateProfileImage(
      @RequestHeader("Authorization") String authorization,
      @RequestParam("arquivo") MultipartFile file,
      @RequestParam("senhaAtual") String currentPassword) {
    SessionStore.User user = required(authorization);
    if (file == null || file.isEmpty()) throw ApiException.badRequest("Escolha uma imagem para o perfil.");
    if (currentPassword == null || currentPassword.isBlank()) {
      throw ApiException.badRequest("Informe sua senha atual para alterar a foto do perfil.");
    }

    String userTable = table(user.type()), userPk = pk(user.type());
    Map<String,Object> row = users.findById(userTable, userPk, user.id());
    if (row == null) throw ApiException.unauthorized("Conta não encontrada");
    PasswordCryptoService.Verification verification = passwords.verify(currentPassword, String.valueOf(row.get("senha")));
    if (!verification.valid()) throw ApiException.unauthorized("Senha atual incorreta");

    String oldImage = string(row.get("imagem"));
    String newImage = uploads.store(file, Set.of(".jpg", ".jpeg", ".png"));
    try {
      int changed = users.updateImage(userTable, userPk, user.id(), newImage);
      if (changed == 0) throw ApiException.badRequest("Não foi possível atualizar a foto do perfil.");
    } catch (RuntimeException exception) {
      uploads.delete(newImage);
      throw exception;
    }
    if (oldImage != null && !oldImage.equals(newImage)) uploads.delete(oldImage);
    return Map.of("mensagem", "Foto do perfil atualizada.", "imagem", newImage);
  }

  @PostMapping("/chave-recuperacao/confirmar-exibicao")
  public Map<String,String> acknowledgeRecoveryKey(@RequestHeader("Authorization") String authorization) {
    SessionStore.User user = required(authorization);
    int changed = users.markRecoveryKeyDisplayed(table(user.type()), pk(user.type()), user.id());
    if (changed == 0) throw ApiException.badRequest("Não foi possível confirmar a exibição da chave de recuperação");
    return Map.of("mensagem", "Exibição da chave confirmada");
  }

  @PatchMapping("/preferencias")
  public Map<String,String> preferences(@RequestHeader("Authorization") String authorization,
                                        @RequestBody ProfileDtos.PreferenceUpdate request) {
    SessionStore.User user = required(authorization);
    users.updatePreferences(table(user.type()), pk(user.type()), user.id(),
        request.visualizarTodosJogos(), request.notificacoesApp(), request.notificacoesEmail());
    return Map.of("mensagem", "Preferências atualizadas");
  }

  private SessionStore.User required(String authorization) {
    SessionStore.User user = sessions.find(AuthController.token(authorization));
    if (user == null) throw ApiException.unauthorized("Autenticação obrigatória");
    return user;
  }

  private static String table(String type) {
    return switch (type) {
      case "Player", "ResponsavelJogo", "Administrador" -> type;
      default -> throw ApiException.forbidden("Tipo de usuário inválido");
    };
  }

  private static String pk(String type) {
    return switch (type) {
      case "Player" -> "idPlayer";
      case "ResponsavelJogo" -> "idResponsavelJogo";
      case "Administrador" -> "idAdministrador";
      default -> throw ApiException.forbidden("Tipo de usuário inválido");
    };
  }

  private static boolean isDefaultProfileImage(String image) {
    if (image == null || image.isBlank()) return true;
    String value = image.trim().toLowerCase();
    String fileName = value.substring(value.lastIndexOf('/') + 1);
    return fileName.startsWith("player-default") || Set.of("player.png", "dev.png", "adm.png", "default-avatar.png").contains(fileName);
  }

  private static String string(Object value) { return value == null ? null : value.toString(); }
  private static boolean truthy(Object value) {
    return Boolean.TRUE.equals(value) || "1".equals(String.valueOf(value)) || "true".equalsIgnoreCase(String.valueOf(value));
  }
}
