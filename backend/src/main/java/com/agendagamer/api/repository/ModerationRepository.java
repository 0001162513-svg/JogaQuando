package com.agendagamer.api.repository;

import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class ModerationRepository {
  private final JdbcTemplate db;

  public ModerationRepository(JdbcTemplate db) {
    this.db = db;
  }

  public List<Map<String,Object>> list(String table) {
    List<Map<String,Object>> rows = switch (table) {
      // O painel administrativo não recebe CPF, CNPJ, e-mails ou data de nascimento.
      case "Player" -> db.queryForList("SELECT idPlayer,nome,nickName,imagem,emailVerificado,estado,justificativa,dataExclusao FROM Player ORDER BY nome");
      case "ResponsavelJogo" -> db.queryForList("SELECT idResponsavelJogo,nome,nickName,imagem,emailVerificado,distribuidora,estado,justificativa,dataExclusao FROM ResponsavelJogo ORDER BY nome");
      case "Jogo" -> db.queryForList("SELECT j.*,r.nome AS responsavelNome,r.nickName AS responsavelNickName FROM Jogo j LEFT JOIN ResponsavelJogo r ON r.idResponsavelJogo=j.idResponsavelJogo ORDER BY j.nome");
      case "Publicacao" -> db.queryForList("SELECT p.*,j.nome AS jogoNome,COALESCE(r.nome,pl.nome) AS autorNome,COALESCE(r.nickName,pl.nickName) AS autorNickName FROM Publicacao p LEFT JOIN Jogo j ON j.idJogo=p.idJogo LEFT JOIN ResponsavelJogo r ON r.idResponsavelJogo=p.idResponsavelJogo LEFT JOIN Player pl ON pl.idPlayer=p.idPlayer ORDER BY p.idpublicacao DESC");
      case "Comentario" -> db.queryForList("SELECT c.*,pl.nome AS autorNome,pl.nickName AS autorNickName,p.nome AS publicacaoNome,p.idJogo FROM Comentario c LEFT JOIN Player pl ON pl.idPlayer=c.idPlayer LEFT JOIN Publicacao p ON p.idpublicacao=c.idPublicacao ORDER BY c.idComentario DESC");
      default -> throw new IllegalArgumentException("Tabela de moderação inválida");
    };
    return rows;
  }

  @Transactional
  public boolean update(String table, String pk, int id, String state, String reason) {
    if (!"desativo".equals(state)) throw new IllegalArgumentException("O painel não permite reativar registros desativados.");
    List<String> current = db.queryForList("SELECT estado FROM " + table + " WHERE " + pk + "=? FOR UPDATE", String.class, id);
    if (current.isEmpty()) return false;
    if ("desativo".equals(current.get(0))) return true;

    changeState(table, pk, id, reason);
    switch (table) {
      case "ResponsavelJogo" -> deactivateResponsibleContent(id, reason);
      case "Player" -> deactivatePlayerContent(id, reason);
      case "Jogo" -> deactivateGameContent(id, reason);
      case "Publicacao" -> deactivatePublicationComments(id, reason);
      default -> { }
    }
    return true;
  }

  private void deactivateResponsibleContent(int responsibleId, String reason) {
    List<Integer> games = db.queryForList("SELECT idJogo FROM Jogo WHERE idResponsavelJogo=? AND COALESCE(estado,'ativo')='ativo'", Integer.class, responsibleId);
    for (Integer gameId : games) deactivateGame(gameId, reason);
  }

  private void deactivatePlayerContent(int playerId, String reason) {
    List<Integer> publications = db.queryForList("SELECT idpublicacao FROM Publicacao WHERE idPlayer=? AND COALESCE(estado,'ativo')='ativo'", Integer.class, playerId);
    for (Integer publicationId : publications) deactivatePublication(publicationId, reason);
    List<Integer> comments = db.queryForList("SELECT idComentario FROM Comentario WHERE idPlayer=? AND COALESCE(estado,'ativo')='ativo'", Integer.class, playerId);
    for (Integer commentId : comments) transition("Comentario", "idComentario", commentId, reason);
  }

  private void deactivateGameContent(int gameId, String reason) {
    List<Integer> publications = db.queryForList("SELECT idpublicacao FROM Publicacao WHERE idJogo=? AND COALESCE(estado,'ativo')='ativo'", Integer.class, gameId);
    for (Integer publicationId : publications) deactivatePublication(publicationId, reason);
  }

  private void deactivateGame(int gameId, String reason) {
    deactivateGameContent(gameId, reason);
    transition("Jogo", "idJogo", gameId, reason);
  }

  private void deactivatePublicationComments(int publicationId, String reason) {
    List<Integer> comments = db.queryForList("SELECT idComentario FROM Comentario WHERE idPublicacao=? AND COALESCE(estado,'ativo')='ativo'", Integer.class, publicationId);
    for (Integer commentId : comments) transition("Comentario", "idComentario", commentId, reason);
  }

  private void deactivatePublication(int publicationId, String reason) {
    deactivatePublicationComments(publicationId, reason);
    transition("Publicacao", "idpublicacao", publicationId, reason);
  }

  private void transition(String table, String pk, int id, String reason) {
    List<String> current = db.queryForList("SELECT estado FROM " + table + " WHERE " + pk + "=? FOR UPDATE", String.class, id);
    if (current.isEmpty() || "desativo".equals(current.get(0))) return;
    changeState(table, pk, id, reason);
  }

  private void changeState(String table, String pk, int id, String reason) {
    String noticeField = table.equals("Jogo") ? ",avisoModeracaoExibido=FALSE" : "";
    db.update("UPDATE " + table + " SET estado='desativo',justificativa=?,dataExclusao=(CURRENT_DATE + INTERVAL '2 months')::date" + noticeField + " WHERE " + pk + "=?",
        reason, id);
  }

  /** Histórico temporário derivado das próprias tabelas; não existe tabela de auditoria. */
  public List<Map<String,Object>> history() {
    return db.queryForList(
        "SELECT tipoRegistro,idRegistro,registro,justificativa,dataExclusao FROM (" +
        " SELECT 'Player' AS tipoRegistro,idPlayer AS idRegistro,nickName AS registro,justificativa,dataExclusao FROM Player WHERE estado='desativo' AND dataExclusao IS NOT NULL" +
        " UNION ALL SELECT 'ResponsavelJogo',idResponsavelJogo,nickName,justificativa,dataExclusao FROM ResponsavelJogo WHERE estado='desativo' AND dataExclusao IS NOT NULL" +
        " UNION ALL SELECT 'Jogo',idJogo,nome,justificativa,dataExclusao FROM Jogo WHERE estado='desativo' AND dataExclusao IS NOT NULL" +
        " UNION ALL SELECT 'Publicacao',idpublicacao,nome,justificativa,dataExclusao FROM Publicacao WHERE estado='desativo' AND dataExclusao IS NOT NULL" +
        " UNION ALL SELECT 'Comentario',idComentario,LEFT(conteudo,120),justificativa,dataExclusao FROM Comentario WHERE estado='desativo' AND dataExclusao IS NOT NULL" +
        ") historicoTemporario ORDER BY dataExclusao ASC"
    );
  }
}
