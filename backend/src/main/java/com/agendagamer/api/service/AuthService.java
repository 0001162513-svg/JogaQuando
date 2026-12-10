package com.agendagamer.api.service;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import com.agendagamer.api.config.SessionStore;
import com.agendagamer.api.dto.AuthDtos;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.repository.UserRepository;
import com.agendagamer.api.security.DocumentValidator;
import com.agendagamer.api.security.NicknameValidator;
import com.agendagamer.api.security.PasswordCryptoService;
import com.agendagamer.api.security.PersonalDataCryptoService;
import com.agendagamer.api.security.EmailFormatValidator;
import com.agendagamer.api.security.PasswordValidator;

@Service
public class AuthService {
  private static final Logger log = LoggerFactory.getLogger(AuthService.class);
  private static final String[] USER_TABLES = {"Player", "ResponsavelJogo", "Administrador"};

  public enum RecoveryEmailStatus {
    EMAIL_ACCEPTED,
    ACCOUNT_NOT_ELIGIBLE,
    EMAIL_NOT_CONFIGURED,
    EMAIL_PROVIDER_REJECTED,
    EMAIL_PROVIDER_UNAVAILABLE,
    EMAIL_PROVIDER_INTERRUPTED,
    EMAIL_CONFIGURATION_INVALID
  }

  public record RecoveryEmailRequestResult(
      RecoveryEmailStatus status, String diagnosticId, Integer providerHttpStatus, String details) {
    public boolean emailAccepted() { return status == RecoveryEmailStatus.EMAIL_ACCEPTED; }
  }

  private final UserRepository users;
  private final PasswordCryptoService passwords;
  private final PersonalDataCryptoService personalData;
  private final SessionStore sessions;
  private final EmailJsService emailJs;

  public AuthService(UserRepository users, PasswordCryptoService passwords,
                     PersonalDataCryptoService personalData, SessionStore sessions,
                     EmailJsService emailJs) {
    this.users = users;
    this.passwords = passwords;
    this.personalData = personalData;
    this.sessions = sessions;
    this.emailJs = emailJs;
  }

  public Map<String,Object> login(AuthDtos.LoginRequest request) {
    if (request == null || request.email() == null || request.email().isBlank()
        || request.senha() == null || request.senha().isBlank()) {
      throw ApiException.badRequest("E-mail e senha são obrigatórios");
    }
    String email = PersonalDataCryptoService.normalizeEmail(request.email());
    validateEmail(email);

    for (String table : USER_TABLES) {
      for (Map<String,Object> row : users.findAll(table)) {
        String savedEmail = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(string(row.get("email"))));
        if (!email.equals(savedEmail)) continue;
        if (!"ativo".equals(String.valueOf(row.get("estado")))) {
          throw ApiException.forbidden("Usuário desativado");
        }
        PasswordCryptoService.Verification verification = passwords.verify(request.senha(), String.valueOf(row.get("senha")));
        if (!verification.valid()) throw ApiException.unauthorized("E-mail ou senha inválidos");

        String idColumn = idColumn(table);
        int id = ((Number) row.get(idColumn)).intValue();

        String birthText = personalData.decrypt(string(row.get("dataNascimento")));
        LocalDate birthDate = birthText == null ? null : LocalDate.parse(birthText);
        SessionStore.User user = new SessionStore.User(table, id,
            email, String.valueOf(row.get("nickName")), String.valueOf(row.get("nome")), birthDate);
        return Map.of("token", sessions.create(user), "tipo", table, "usuario", user);
      }
    }
    throw ApiException.unauthorized("E-mail ou senha inválidos");
  }

  public synchronized Map<String,String> registerPlayer(AuthDtos.PlayerRegistration r) {
    if (r == null) throw ApiException.badRequest("Informe os dados do cadastro.");
    validateCommon(r.nome(), r.nickName(), r.email(), r.senha(), r.confirmacaoSenha(), r.dataNascimento());
    if (!DocumentValidator.isValidCpf(r.cpf())) {
      throw ApiException.badRequest("CPF inválido. Informe 11 dígitos e confira os verificadores.");
    }
    String email = PersonalDataCryptoService.normalizeEmail(r.email());
    String nickname = r.nickName().trim();
    String cpf = DocumentValidator.normalizeCpf(r.cpf());
    LocalDate birth = parseBirthDate(r.dataNascimento());
    ensureUnique(email, cpf, nickname, null, null);

    String recovery = key(), verification = key();
    try {
      users.insertPlayer(r.nome().trim(), nickname, personalData.encrypt(cpf),
          personalData.encrypt(birth.toString()), personalData.encrypt(email),
          passwords.encrypt(r.senha()), recovery, verification);
    } catch (DuplicateKeyException ex) {
      throw ApiException.conflict("Este nickname já está em uso. Escolha outro.");
    }
    boolean emailSent = emailJs.sendVerificationEmail(email, r.nome().trim(), verification);
    return Map.of("mensagem", "Cadastro realizado", "tokenVerificacao", verification,
        "emailEnviado", Boolean.toString(emailSent));
  }

  public synchronized Map<String,String> registerResponsible(AuthDtos.ResponsibleRegistration r) {
    if (r == null) throw ApiException.badRequest("Informe os dados do cadastro.");
    validateCommon(r.nome(), r.nickName(), r.email(), r.senha(), r.confirmacaoSenha(), r.dataNascimento());
    if (!DocumentValidator.isValidCpf(r.cpf())) {
      throw ApiException.badRequest("CPF inválido. Informe 11 dígitos e confira os verificadores.");
    }
    boolean indie = Boolean.TRUE.equals(r.souDesenvolvedorIndie());
    if (!indie && (r.distribuidora() == null || r.distribuidora().isBlank()
        || r.cnpj() == null || r.cnpj().isBlank()
        || r.emailEmpresarial() == null || r.emailEmpresarial().isBlank())) {
      throw ApiException.badRequest("Para cadastro sem perfil indie, informe distribuidora, CNPJ e e-mail empresarial.");
    }
    String email = PersonalDataCryptoService.normalizeEmail(r.email());
    String nickname = r.nickName().trim();
    String cpf = DocumentValidator.normalizeCpf(r.cpf());
    if (r.cnpj() != null && !r.cnpj().isBlank() && !DocumentValidator.isValidCnpj(r.cnpj())) {
      throw ApiException.badRequest("CNPJ inválido. Informe 14 posições e confira os dígitos verificadores.");
    }
    String cnpj = DocumentValidator.normalizeCnpj(r.cnpj());
    String companyEmail = r.emailEmpresarial() == null || r.emailEmpresarial().isBlank()
        ? null : PersonalDataCryptoService.normalizeEmail(r.emailEmpresarial());
    if (companyEmail != null) validateEmail(companyEmail);
    LocalDate birth = parseBirthDate(r.dataNascimento());
    ensureUnique(email, cpf, nickname, companyEmail, cnpj);

    String recovery = key(), verification = key();
    try {
      users.insertResponsible(r.nome().trim(), nickname, r.distribuidora(),
          personalData.encrypt(cpf), cnpj,
          personalData.encrypt(birth.toString()), personalData.encrypt(email),
          personalData.encrypt(companyEmail), passwords.encrypt(r.senha()), recovery, verification);
    } catch (DuplicateKeyException ex) {
      throw ApiException.conflict("Este nickname ou CNPJ já está cadastrado.");
    }
    boolean emailSent = emailJs.sendVerificationEmail(email, r.nome().trim(), verification);
    return Map.of("mensagem", "Cadastro realizado", "tokenVerificacao", verification,
        "emailEnviado", Boolean.toString(emailSent));
  }

  public void reset(AuthDtos.PasswordReset r) {
    if (r == null || r.novaSenha() == null || r.chaveRecuperacao() == null || r.chaveRecuperacao().isBlank()) {
      throw ApiException.badRequest("Informe o e-mail, a chave de recuperação e a nova senha.");
    }
    validatePasswordReset(r.novaSenha(), r.confirmacaoSenha());
    if (r.email() == null || r.email().isBlank()) throw ApiException.badRequest("Informe o e-mail cadastrado");
    String email = PersonalDataCryptoService.normalizeEmail(r.email());
    validateEmail(email);
    int changed = 0;
    for (String table : new String[]{"Player", "ResponsavelJogo"}) {
      String idColumn = idColumn(table);
      for (Map<String,Object> row : users.findAll(table)) {
        String savedEmail = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(string(row.get("email"))));
        if (email.equals(savedEmail) && r.chaveRecuperacao().equals(string(row.get("chaveRecuperacao")))) {
          int id = ((Number) row.get(idColumn)).intValue();
          changed += users.updatePassword(table, idColumn, id, r.chaveRecuperacao(), passwords.encrypt(r.novaSenha()));
        }
      }
    }
    if (changed == 0) throw new ApiException(HttpStatus.BAD_REQUEST, "Chave de recuperação inválida");
  }

  /**
   * Solicita um token de redefinição pelo e-mail principal da conta.
   * Por segurança, só envia para contas Player/Responsável ativas e com e-mail confirmado.
   * A resposta não deve revelar se o endereço existe.
   */
  /**
   * Compatibilidade com chamadas simples: true significa somente que o EmailJS aceitou o envio.
   * Para a página, use a versão com diagnóstico, que diferencia cada etapa.
   */
  public boolean requestPasswordResetByEmail(String requestedEmail) {
    return requestPasswordResetByEmailWithDiagnostics(requestedEmail, diagnosticCode()).emailAccepted();
  }

  public RecoveryEmailRequestResult requestPasswordResetByEmailWithDiagnostics(
      String requestedEmail, String diagnosticId) {
    log.info("[{}] Iniciada solicitação de recuperação por e-mail.", diagnosticId);
    if (requestedEmail == null || requestedEmail.isBlank()) {
      throw ApiException.badRequest("Informe o e-mail cadastrado.");
    }
    String email = PersonalDataCryptoService.normalizeEmail(requestedEmail);
    validateEmail(email);

    for (String table : new String[]{"Player", "ResponsavelJogo"}) {
      String idColumn = idColumn(table);
      for (Map<String,Object> row : users.findAll(table)) {
        String savedEmail = PersonalDataCryptoService.normalizeEmail(
            personalData.decrypt(string(mapValue(row, "email"))));
        if (!email.equals(savedEmail)) continue;

        if (!"ativo".equalsIgnoreCase(string(mapValue(row, "estado")))) {
          log.info("[{}] Solicitação encerrada sem envio: conta localizada, mas inativa.", diagnosticId);
          return new RecoveryEmailRequestResult(
              RecoveryEmailStatus.ACCOUNT_NOT_ELIGIBLE, diagnosticId, null, null);
        }
        if (!truthy(mapValue(row, "emailVerificado"))) {
          log.info("[{}] Solicitação encerrada sem envio: conta localizada, mas o e-mail ainda não foi confirmado.",
              diagnosticId);
          return new RecoveryEmailRequestResult(
              RecoveryEmailStatus.ACCOUNT_NOT_ELIGIBLE, diagnosticId, null, null);
        }

        // Verifica a configuração antes de gravar token ou consumir uma tentativa do limite.
        var missingConfiguration = emailJs.recoveryConfigurationProblems();
        if (!missingConfiguration.isEmpty()) {
          String names = String.join(", ", missingConfiguration);
          log.warn("[{}] Conta elegível, mas EmailJS não está configurado. Variáveis pendentes: {}",
              diagnosticId, names);
          return new RecoveryEmailRequestResult(
              RecoveryEmailStatus.EMAIL_NOT_CONFIGURED, diagnosticId, null, names);
        }

        int id = ((Number) mapValue(row, idColumn)).intValue();
        String resetToken = key();
        int issued = users.issuePasswordRecoveryToken(table, idColumn, id, resetToken);
        if (issued < 0) {
          log.warn("[{}] Solicitação bloqueada pelo limite de 3 pedidos em 8 horas.", diagnosticId);
          throw new ApiException(HttpStatus.TOO_MANY_REQUESTS,
              "Você atingiu o limite de 3 pedidos de recuperação em 8 horas. Tente novamente depois.");
        }
        if (issued == 0) {
          log.info("[{}] Solicitação encerrada: a conta deixou de ser elegível antes de registrar o token.",
              diagnosticId);
          return new RecoveryEmailRequestResult(
              RecoveryEmailStatus.ACCOUNT_NOT_ELIGIBLE, diagnosticId, null, null);
        }

        // Reutiliza o mesmo serviço e o mesmo template da chave de recuperação.
        // O token temporário é enviado no parâmetro existente chave_recuperacao.
        EmailJsService.DeliveryResult delivery = emailJs.sendRecoveryKeyEmailWithDiagnostics(
            email, string(mapValue(row, "nome")), resetToken, diagnosticId);
        RecoveryEmailStatus status = switch (delivery.status()) {
          case ACCEPTED -> RecoveryEmailStatus.EMAIL_ACCEPTED;
          case NOT_CONFIGURED -> RecoveryEmailStatus.EMAIL_NOT_CONFIGURED;
          case REJECTED -> RecoveryEmailStatus.EMAIL_PROVIDER_REJECTED;
          case NETWORK_ERROR -> RecoveryEmailStatus.EMAIL_PROVIDER_UNAVAILABLE;
          case INTERRUPTED -> RecoveryEmailStatus.EMAIL_PROVIDER_INTERRUPTED;
          case INVALID_CONFIGURATION -> RecoveryEmailStatus.EMAIL_CONFIGURATION_INVALID;
        };
        if (delivery.accepted()) {
          log.info("[{}] Fluxo concluído: EmailJS aceitou o pedido. Token temporário enviado pelo template existente.",
              diagnosticId);
        } else {
          // O provedor recusou ou não recebeu o envio. Invalida o token para impedir
          // que um token que não chegou ao usuário seja usado; o limite de tentativas fica preservado.
          users.clearPasswordRecoveryTokenPreservingLimit(table, idColumn, id, resetToken);
          log.warn("[{}] Envio não concluído na etapa EmailJS: {}. Token temporário invalidado; contador preservado.",
              diagnosticId, delivery.status());
        }
        return new RecoveryEmailRequestResult(
            status, diagnosticId, delivery.httpStatus(), delivery.details());
      }
    }

    // A resposta pública não revela se o endereço está cadastrado.
    log.info("[{}] Solicitação encerrada sem envio: nenhum cadastro elegível correspondente.", diagnosticId);
    return new RecoveryEmailRequestResult(
        RecoveryEmailStatus.ACCOUNT_NOT_ELIGIBLE, diagnosticId, null, null);
  }

  private static String diagnosticCode() {
    return UUID.randomUUID().toString().substring(0, 8).toUpperCase();
  }

  /** Redefine a senha com token enviado por e-mail; o UPDATE garante uso único e expiração. */
  public void resetWithToken(AuthDtos.PasswordResetWithToken request) {
    if (request == null || request.email() == null || request.email().isBlank()
        || request.token() == null || request.token().isBlank()) {
      throw ApiException.badRequest("Informe o e-mail e o token recebido.");
    }
    validatePasswordReset(request.novaSenha(), request.confirmacaoSenha());

    String email = PersonalDataCryptoService.normalizeEmail(request.email());
    validateEmail(email);
    String token = request.token().trim();

    for (String table : new String[]{"Player", "ResponsavelJogo"}) {
      String idColumn = idColumn(table);
      for (Map<String,Object> row : users.findAll(table)) {
        String savedEmail = PersonalDataCryptoService.normalizeEmail(
            personalData.decrypt(string(mapValue(row, "email"))));
        if (!email.equals(savedEmail)) continue;

        int id = ((Number) mapValue(row, idColumn)).intValue();
        int changed = users.updatePasswordWithRecoveryToken(
            table, idColumn, id, token, passwords.encrypt(request.novaSenha()));
        if (changed > 0) return;
      }
    }
    throw new ApiException(HttpStatus.BAD_REQUEST, "Token inválido, expirado ou já utilizado.");
  }

  private void validatePasswordReset(String newPassword, String confirmation) {
    validate(newPassword);
    if (!PasswordValidator.confirmationMatches(newPassword, confirmation)) {
      throw ApiException.badRequest("A confirmação da nova senha não corresponde.");
    }
  }

  public void verify(String token) {
    int changed = 0;
    for (String table : USER_TABLES) changed += users.verifyEmail(table, token);
    if (changed == 0) throw new ApiException(HttpStatus.BAD_REQUEST, "Token de verificação inválido ou expirado");
  }

  private void validateCommon(String name, String nickname, String email, String password,
                              String confirmation, String birthDate) {
    if (name == null || name.isBlank() || nickname == null || nickname.isBlank() || email == null || email.isBlank()) {
      throw ApiException.badRequest("Nome, nome de usuário e e-mail são obrigatórios");
    }
    if (!NicknameValidator.isValidFullName(name)) {
      throw ApiException.badRequest("Informe seu nome completo, com nome e sobrenome, usando apenas letras.");
    }
    if (!NicknameValidator.isAllowed(nickname)) {
      throw ApiException.badRequest("Este nome de usuário não é permitido. Remova termos ofensivos ou reservados e escolha outro apelido.");
    }
    validateEmail(PersonalDataCryptoService.normalizeEmail(email));
    validate(password);
    if (!PasswordValidator.confirmationMatches(password, confirmation)) {
      throw ApiException.badRequest("A confirmação da senha não corresponde.");
    }
    parseBirthDate(birthDate);
  }

  private void ensureUnique(String email, String cpf, String nickname, String companyEmail, String cnpj) {
    if (emailUsed(email, null, null)) throw ApiException.conflict("Este e-mail já está cadastrado.");
    if (cpfUsed(cpf)) throw ApiException.conflict("Este CPF já está cadastrado.");
    if (cnpj != null && !cnpj.isBlank() && cnpjUsed(cnpj)) throw ApiException.conflict("Este CNPJ já está cadastrado.");
    for (String table : USER_TABLES) {
      if (users.countNickname(table, nickname) > 0) throw ApiException.conflict("Este nome de usuário já está em uso.");
    }
    if (companyEmail != null) {
      if (companyEmail.equals(email)) {
        throw ApiException.conflict("O e-mail empresarial deve ser diferente do e-mail de acesso.");
      }
      if (emailUsed(companyEmail, null, null)) {
        throw ApiException.conflict("Este e-mail empresarial já está sendo utilizado.");
      }
    }
  }

  private boolean emailUsed(String email, String ignoredTable, Integer ignoredId) {
    String wanted = PersonalDataCryptoService.normalizeEmail(email);
    for (String table : USER_TABLES) {
      String idColumn = idColumn(table);
      for (Map<String,Object> row : users.findAll(table)) {
        int id = ((Number) row.get(idColumn)).intValue();
        boolean ignoreCurrent = table.equals(ignoredTable) && ignoredId != null && id == ignoredId;
        String savedEmail = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(string(row.get("email"))));
        if (!ignoreCurrent && wanted.equals(savedEmail)) return true;
        String businessEmail = PersonalDataCryptoService.normalizeEmail(personalData.decrypt(string(row.get("emailEmpresarial"))));
        if (!businessEmail.isBlank() && wanted.equals(businessEmail)) return true;
      }
    }
    return false;
  }

  private boolean cpfUsed(String cpf) {
    String wanted = PersonalDataCryptoService.normalizeCpf(cpf);
    for (String table : USER_TABLES) {
      for (Map<String,Object> row : users.findAll(table)) {
        String savedCpf = PersonalDataCryptoService.normalizeCpf(personalData.decrypt(string(row.get("cpf"))));
        if (!savedCpf.isBlank() && wanted.equals(savedCpf)) return true;
      }
    }
    return false;
  }

  private boolean cnpjUsed(String cnpj) {
    String wanted = DocumentValidator.normalizeCnpj(cnpj);
    for (Map<String,Object> row : users.findAll("ResponsavelJogo")) {
      String saved = DocumentValidator.normalizeCnpj(string(row.get("cnpj")));
      if (!saved.isBlank() && wanted.equals(saved)) return true;
    }
    return false;
  }

  public static LocalDate parseBirthDate(String value) {
    try {
      LocalDate date = LocalDate.parse(value);
      LocalDate min = AgePolicy.minimumBirthDate();
      LocalDate max = AgePolicy.maximumBirthDate();
      if (date.isBefore(min) || date.isAfter(max)) {
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");
        throw ApiException.badRequest("O cadastro aceita pessoas de 14 a 80 anos. Informe uma data de nascimento entre "
            + min.format(formatter) + " e " + max.format(formatter) + ".");
      }
      return date;
    } catch (ApiException ex) {
      throw ex;
    } catch (Exception ex) {
      throw ApiException.badRequest("Data de nascimento inválida. Use o formato dd/mm/aaaa.");
    }
  }

  private static String idColumn(String table) {
    return switch (table) {
      case "Player" -> "idPlayer";
      case "ResponsavelJogo" -> "idResponsavelJogo";
      case "Administrador" -> "idAdministrador";
      default -> throw new IllegalArgumentException("Tabela de usuário inválida");
    };
  }

  private static Object mapValue(Map<String,Object> row, String key) {
    if (row == null || key == null) return null;
    if (row.containsKey(key)) return row.get(key);
    for (Map.Entry<String,Object> entry : row.entrySet()) {
      if (key.equalsIgnoreCase(entry.getKey())) return entry.getValue();
    }
    return null;
  }

  private static boolean truthy(Object value) {
    return Boolean.TRUE.equals(value) || "1".equals(String.valueOf(value))
        || "true".equalsIgnoreCase(String.valueOf(value));
  }

  private static String string(Object value) { return value == null ? null : value.toString(); }
  private static String key() { return UUID.randomUUID().toString(); }
  public static void validateEmail(String email) {
    if (!EmailFormatValidator.isValid(email)) {
      throw ApiException.badRequest("Informe um endereço de e-mail em formato válido, como voce@email.com.");
    }
  }

  public static void validate(String value) {
    if (!PasswordValidator.isValid(value)) {
      throw ApiException.badRequest("A senha deve ter ao menos 8 caracteres, uma maiúscula e um caractere especial");
    }
  }
}
