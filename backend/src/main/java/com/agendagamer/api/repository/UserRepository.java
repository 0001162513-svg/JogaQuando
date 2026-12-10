package com.agendagamer.api.repository;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {
  private final JdbcTemplate db;

  public UserRepository(JdbcTemplate db) { this.db = db; }

  public List<Map<String,Object>> findAll(String table) {
    return db.queryForList("SELECT * FROM " + table);
  }

  public Map<String,Object> findById(String table, String idColumn, int id) {
    return db.queryForList("SELECT * FROM " + table + " WHERE " + idColumn + "=?", id)
        .stream().findFirst().orElse(null);
  }

  /** Consulta o estado da verificação sem expor ou modificar outros dados da conta. */
  public boolean isEmailVerified(String userType, int id) {
    String sql = switch (userType) {
      case "Player" -> "SELECT emailVerificado FROM Player WHERE idPlayer=?";
      case "ResponsavelJogo" -> "SELECT emailVerificado FROM ResponsavelJogo WHERE idResponsavelJogo=?";
      case "Administrador" -> "SELECT emailVerificado FROM Administrador WHERE idAdministrador=?";
      default -> throw new IllegalArgumentException("Tipo de usuário inválido");
    };
    return db.query(sql, rs -> rs.next() && rs.getBoolean("emailverificado"), id);
  }

  /** Retorna somente campos públicos do perfil; não seleciona CPF, e-mail ou senha. */
  public Map<String,Object> findPublicProfile(String table, int id) {
    String sql = switch (table) {
      case "Player" -> "SELECT idPlayer AS id,nome,nickName,imagem,dataNascimento,emailVerificado,estado FROM Player WHERE idPlayer=?";
      case "ResponsavelJogo" -> "SELECT idResponsavelJogo AS id,nome,nickName,imagem,dataNascimento,emailVerificado,estado FROM ResponsavelJogo WHERE idResponsavelJogo=?";
      case "Administrador" -> "SELECT idAdministrador AS id,nome,nickName,imagem,dataNascimento,emailVerificado,estado FROM Administrador WHERE idAdministrador=?";
      default -> throw new IllegalArgumentException("Tipo de usuário inválido");
    };
    return db.queryForList(sql,id).stream().findFirst().orElse(null);
  }

  public int countNickname(String table, String nickname) {
    return db.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE LOWER(nickName)=LOWER(?)", Integer.class, nickname);
  }

  public void insertPlayer(String nome, String nick, String cpf, String nascimento,
                           String email, String senha, String chave, String token) {
    db.update("INSERT INTO Player(nome,nickName,cpf,dataNascimento,email,senha,chaveRecuperacao,token,tokenTipo,tokenValidade,estado) " +
        "VALUES(?,?,?,?,?,?,?,?,'verificacao',(NOW() + INTERVAL '24 hours'),'ativo')",
        nome,nick,cpf,nascimento,email,senha,chave,token);
  }

  public void insertResponsible(String nome, String nick, String distribuidora, String cpf,
                                String cnpj, String nascimento, String email, String emailEmpresarial,
                                String senha, String chave, String token) {
    db.update("INSERT INTO ResponsavelJogo(nome,nickName,distribuidora,cpf,cnpj,dataNascimento,email,emailEmpresarial,senha,chaveRecuperacao,token,tokenTipo,tokenValidade,estado) " +
        "VALUES(?,?,?,?,?,?,?,?,?,?,?,'verificacao',(NOW() + INTERVAL '24 hours'),'ativo')",
        nome,nick,emptyToNull(distribuidora),cpf,emptyToNull(cnpj),nascimento,email,
        emptyToNull(emailEmpresarial),senha,chave,token);
  }

  public void updatePasswordById(String table, String idColumn, int id, String encrypted) {
    db.update("UPDATE " + table + " SET senha=? WHERE " + idColumn + "=?", encrypted, id);
  }

  public int updatePassword(String table, String idColumn, int id, String key, String encrypted) {
    // Se já houve pedido por e-mail, mantém apenas o contador da janela de 8h.
    // A chave continua sendo uma forma independente de trocar a senha.
    return db.update("UPDATE " + table + " SET senha=?, " +
        "token=CASE WHEN tokenTipo='recuperacao_senha' " +
        "THEN '|' || split_part(token,'|',2) || '|' || split_part(token,'|',3) ELSE NULL END, " +
        "tokenTipo=CASE WHEN tokenTipo='recuperacao_senha' THEN tokenTipo ELSE NULL END, " +
        "tokenValidade=NULL WHERE " + idColumn + "=? AND chaveRecuperacao=?",
        encrypted,id,key);
  }

  /**
   * Registra uma solicitação de redefinição de senha, com no máximo 3 pedidos em 8 horas.
   * A janela e o contador ficam codificados no próprio campo token (VARCHAR(64)):
   * UUID|inicioDaJanelaEpoch|quantidade. Não é necessária tabela ou coluna nova.
   *
   * Retorna 1 quando registrou, 0 quando a conta não está elegível e -1 quando atingiu o limite.
   * O bloqueio da linha evita que dois pedidos simultâneos ultrapassem o limite.
   */
  @Transactional
  public int issuePasswordRecoveryToken(String table, String idColumn, int id, String token) {
    List<Map<String,Object>> rows = db.queryForList(
        "SELECT token,tokenTipo,EXTRACT(EPOCH FROM NOW())::BIGINT AS agora " +
        "FROM " + table + " WHERE " + idColumn + "=? AND estado='ativo' " +
        "AND emailVerificado=TRUE FOR UPDATE", id);
    if (rows.isEmpty()) return 0;

    Map<String,Object> state = rows.getFirst();
    long now = ((Number) valueIgnoreCase(state, "agora")).longValue();
    String storedToken = stringValue(valueIgnoreCase(state, "token"));
    String storedType = stringValue(valueIgnoreCase(state, "tokenTipo"));
    RecoveryWindow window = nextRecoveryWindow(storedType, storedToken, now);
    if (!window.allowed()) return -1;

    String persistedToken = token + "|" + window.startedAt() + "|" + window.requests();
    if (persistedToken.length() > 64) {
      throw new IllegalArgumentException("Token de recuperação excede o tamanho permitido.");
    }
    return db.update("UPDATE " + table + " SET token=?,tokenTipo='recuperacao_senha'," +
        "tokenValidade=(NOW() + INTERVAL '4 hours') WHERE " + idColumn + "=? " +
        "AND estado='ativo' AND emailVerificado=TRUE",
        persistedToken, id);
  }

  /**
   * Invalida o token temporário quando o provedor de e-mail não aceita o envio,
   * mas preserva o contador de tentativas da janela de 8 horas.
   */
  public int clearPasswordRecoveryTokenPreservingLimit(
      String table, String idColumn, int id, String token) {
    return db.update("UPDATE " + table + " SET " +
        "token='|' || split_part(token,'|',2) || '|' || split_part(token,'|',3), " +
        "tokenValidade=NULL WHERE " + idColumn + "=? " +
        "AND split_part(token,'|',1)=? AND tokenTipo='recuperacao_senha'",
        id, token);
  }

  /** Atualiza a senha somente se o token enviado corresponder ao token armazenado e estiver válido. */
  public int updatePasswordWithRecoveryToken(String table, String idColumn, int id,
                                             String token, String encrypted) {
    // Mantém o contador da janela de 8 horas, mas remove o UUID utilizado.
    // Assim o token não pode ser reutilizado e a redefinição bem-sucedida não zera o limite.
    return db.update("UPDATE " + table + " SET senha=?, " +
        "token='|' || split_part(token,'|',2) || '|' || split_part(token,'|',3), " +
        "tokenTipo='recuperacao_senha',tokenValidade=NULL " +
        "WHERE " + idColumn + "=? AND split_part(token,'|',1)=? " +
        "AND tokenTipo='recuperacao_senha' AND tokenValidade>=NOW() " +
        "AND estado='ativo' AND emailVerificado=TRUE",
        encrypted, id, token);
  }

  static RecoveryWindow nextRecoveryWindow(String tokenType, String storedToken, long nowEpoch) {
    if (!"recuperacao_senha".equals(tokenType) || storedToken == null) {
      return new RecoveryWindow(true, nowEpoch, 1);
    }
    String[] parts = storedToken.split("\\|", -1);
    if (parts.length != 3) return new RecoveryWindow(true, nowEpoch, 1);
    try {
      long startedAt = Long.parseLong(parts[1]);
      int requests = Integer.parseInt(parts[2]);
      long elapsed = nowEpoch - startedAt;
      if (startedAt <= 0 || requests < 1 || requests > 3 || elapsed < 0 || elapsed >= 8 * 60 * 60L) {
        return new RecoveryWindow(true, nowEpoch, 1);
      }
      if (requests >= 3) return new RecoveryWindow(false, startedAt, requests);
      return new RecoveryWindow(true, startedAt, requests + 1);
    } catch (NumberFormatException exception) {
      return new RecoveryWindow(true, nowEpoch, 1);
    }
  }

  record RecoveryWindow(boolean allowed, long startedAt, int requests) {}

  private static Object valueIgnoreCase(Map<String,Object> row, String key) {
    for (Map.Entry<String,Object> entry : row.entrySet()) {
      if (key.equalsIgnoreCase(entry.getKey())) return entry.getValue();
    }
    return null;
  }

  private static String stringValue(Object value) {
    return value == null ? null : value.toString();
  }

  public int verifyEmail(String table, String token) {
    return db.update("UPDATE " + table + " SET emailVerificado=true,token=NULL,tokenTipo=NULL,tokenValidade=NULL WHERE token=? AND tokenTipo='verificacao' AND tokenValidade>=NOW()", token);
  }

  public void updateProfile(String table, String idColumn, int id, String nome, String email) {
    db.update("UPDATE " + table + " SET nome=?,email=? WHERE " + idColumn + "=?", nome,email,id);
  }

  /** Atualiza o e-mail e invalida a confirmação anterior, usando os campos de token já existentes. */
  public void updateProfileAndRequireEmailVerification(String table, String idColumn, int id,
                                                       String nome, String encryptedEmail, String token) {
    db.update("UPDATE " + table + " SET nome=?,email=?,emailVerificado=FALSE,token=?,tokenTipo='verificacao'," +
        "tokenValidade=(NOW() + INTERVAL '24 hours') WHERE " + idColumn + "=?",
        nome, encryptedEmail, token, id);
  }

  public void issueEmailVerification(String table, String idColumn, int id, String token) {
    db.update("UPDATE " + table + " SET emailVerificado=FALSE,token=?,tokenTipo='verificacao'," +
        "tokenValidade=(NOW() + INTERVAL '24 hours') WHERE " + idColumn + "=?",
        token, id);
  }

  public int verifyEmailForUser(String table, String idColumn, int id, String token) {
    return db.update("UPDATE " + table + " SET emailVerificado=TRUE,token=NULL,tokenTipo=NULL,tokenValidade=NULL " +
        "WHERE " + idColumn + "=? AND token=? AND tokenTipo='verificacao' AND tokenValidade>=NOW()",
        id, token);
  }

  public int updateImage(String table, String idColumn, int id, String imagePath) {
    return db.update("UPDATE " + table + " SET imagem=? WHERE " + idColumn + "=?", imagePath, id);
  }

  public void updatePreferences(String table, String idColumn, int id, Boolean allGames, Boolean app, Boolean email) {
    db.update("UPDATE " + table + " SET visualizarTodosJogos=COALESCE(?,visualizarTodosJogos), notificacoesApp=COALESCE(?,notificacoesApp), notificacoesEmail=COALESCE(?,notificacoesEmail) WHERE " + idColumn + "=?",allGames,app,email,id);
  }

  public int markRecoveryKeyDisplayed(String table, String idColumn, int id) {
    return db.update("UPDATE " + table + " SET chaveRecuperacaoExibida=TRUE WHERE " + idColumn + "=? AND COALESCE(emailVerificado,TRUE)=TRUE AND chaveRecuperacaoExibida=FALSE",id);
  }

  private static String emptyToNull(String value) { return value == null || value.isBlank() ? null : value; }
}
