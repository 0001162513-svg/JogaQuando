package com.agendagamer.api.repository;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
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
    return db.update("UPDATE " + table + " SET senha=?,token=NULL,tokenTipo=NULL,tokenValidade=NULL WHERE " + idColumn + "=? AND chaveRecuperacao=?",
        encrypted,id,key);
  }

  /** Guarda token de redefinição usando os campos existentes, sem alterar o esquema. */
  public void issuePasswordRecoveryToken(String table, String idColumn, int id, String token) {
    db.update("UPDATE " + table + " SET token=?,tokenTipo='recuperacao_senha'," +
        "tokenValidade=(NOW() + INTERVAL '4 hours') WHERE " + idColumn + "=? " +
        "AND estado='ativo' AND emailVerificado=TRUE",
        token, id);
  }

  /** Atualiza a senha apenas se o token pertencer à conta, estiver válido e ainda não tiver sido usado. */
  public int updatePasswordWithRecoveryToken(String table, String idColumn, int id,
                                             String token, String encrypted) {
    return db.update("UPDATE " + table + " SET senha=?,token=NULL,tokenTipo=NULL,tokenValidade=NULL " +
        "WHERE " + idColumn + "=? AND token=? AND tokenTipo='recuperacao_senha' " +
        "AND tokenValidade>=NOW() AND estado='ativo'",
        encrypted, id, token);
  }

  /** Remove somente o token recém-gerado, sem apagar um pedido mais recente. */
  public void clearPasswordRecoveryToken(String table, String idColumn, int id, String token) {
    db.update("UPDATE " + table + " SET token=NULL,tokenTipo=NULL,tokenValidade=NULL " +
        "WHERE " + idColumn + "=? AND token=? AND tokenTipo='recuperacao_senha'",
        id, token);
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
