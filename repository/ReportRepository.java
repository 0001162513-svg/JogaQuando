package com.agendagamer.api.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Acesso à tabela Denuncia. Os nomes de colunas dinâmicos vêm exclusivamente de listas permitidas. */
@Repository
public class ReportRepository {
  private final JdbcTemplate db;

  public ReportRepository(JdbcTemplate db) {
    this.db = db;
  }

  public void lockReporter(String reporterColumn, int reporterId) {
    requireReporterColumn(reporterColumn);
    String table = "idPlayer".equals(reporterColumn) ? "Player" : "ResponsavelJogo";
    String pk = "idPlayer".equals(reporterColumn) ? "idPlayer" : "idResponsavelJogo";
    db.queryForObject("SELECT " + pk + " FROM " + table + " WHERE " + pk + "=? FOR UPDATE",
        Integer.class, reporterId);
  }

  public int countPending(String reporterColumn, int reporterId) {
    requireReporterColumn(reporterColumn);
    Integer count = db.queryForObject("SELECT COUNT(*) FROM Denuncia WHERE " + reporterColumn +
        "=? AND estado='pendente'", Integer.class, reporterId);
    return count == null ? 0 : count;
  }

  public boolean alreadyReported(String reporterColumn, int reporterId,
                                 String targetColumn, int targetId) {
    requireReporterColumn(reporterColumn);
    requireTargetColumn(targetColumn);
    Integer count = db.queryForObject("SELECT COUNT(*) FROM Denuncia WHERE " + reporterColumn +
        "=? AND " + targetColumn + "=?", Integer.class, reporterId, targetId);
    return count != null && count > 0;
  }

  public boolean targetExistsActive(String targetColumn, int targetId) {
    String sql = switch (targetColumn) {
      case "idPlayerDenunciado" -> "SELECT COUNT(*) FROM Player WHERE idPlayer=? AND COALESCE(estado,'ativo')='ativo'";
      case "idResponsavelDenunciado" -> "SELECT COUNT(*) FROM ResponsavelJogo WHERE idResponsavelJogo=? AND COALESCE(estado,'ativo')='ativo'";
      case "idJogo" -> "SELECT COUNT(*) FROM Jogo WHERE idJogo=? AND COALESCE(estado,'ativo')='ativo'";
      case "idPublicacao" -> "SELECT COUNT(*) FROM Publicacao p JOIN Jogo j ON j.idJogo=p.idJogo " +
          "WHERE p.idpublicacao=? AND COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo'";
      case "idComentario" -> "SELECT COUNT(*) FROM Comentario c JOIN Publicacao p ON p.idpublicacao=c.idPublicacao " +
          "JOIN Jogo j ON j.idJogo=p.idJogo WHERE c.idComentario=? AND COALESCE(c.estado,'ativo')='ativo' " +
          "AND COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo'";
      default -> throw new IllegalArgumentException("Tipo de conteúdo inválido.");
    };
    Integer count = db.queryForObject(sql, Integer.class, targetId);
    return count != null && count > 0;
  }

  public boolean isOwnedByReporter(String targetColumn, int targetId,
                                   String reporterColumn, int reporterId) {
    requireReporterColumn(reporterColumn);
    requireTargetColumn(targetColumn);
    if ("idPlayerDenunciado".equals(targetColumn)) {
      return "idPlayer".equals(reporterColumn) && targetId == reporterId;
    }
    if ("idResponsavelDenunciado".equals(targetColumn)) {
      return "idResponsavelJogo".equals(reporterColumn) && targetId == reporterId;
    }
    if ("idJogo".equals(targetColumn) && !"idResponsavelJogo".equals(reporterColumn)) return false;
    if ("idComentario".equals(targetColumn) && !"idPlayer".equals(reporterColumn)) return false;
    String sql = switch (targetColumn) {
      case "idJogo" -> "SELECT COUNT(*) FROM Jogo WHERE idJogo=? AND idResponsavelJogo=?";
      case "idPublicacao" -> "SELECT COUNT(*) FROM Publicacao WHERE idpublicacao=? AND " + reporterColumn + "=?";
      case "idComentario" -> "SELECT COUNT(*) FROM Comentario WHERE idComentario=? AND idPlayer=?";
      default -> throw new IllegalArgumentException("Tipo de conteúdo inválido.");
    };
    Integer count = db.queryForObject(sql, Integer.class, targetId, reporterId);
    return count != null && count > 0;
  }

  public Integer gameIdForComment(int commentId) {
    return db.query("SELECT p.idJogo FROM Comentario c JOIN Publicacao p ON p.idpublicacao=c.idPublicacao " +
        "WHERE c.idComentario=? AND COALESCE(c.estado,'ativo')='ativo' " +
        "AND COALESCE(p.estado,'ativo')='ativo'",
        rs -> rs.next() ? rs.getInt("idJogo") : null, commentId);
  }

  public void insert(String reporterColumn, int reporterId, String targetColumn,
                     int targetId, String description, LocalDate reportDate) {
    requireReporterColumn(reporterColumn);
    requireTargetColumn(targetColumn);
    db.update("INSERT INTO Denuncia(descricao,dataDenuncia,estado," + reporterColumn + "," + targetColumn +
        ") VALUES(?,?,'pendente',?,?)", description, reportDate, reporterId, targetId);
  }

  public List<Map<String,Object>> listForAdmin() {
    return db.queryForList("""
        SELECT d.idDenuncia,d.descricao,d.dataDenuncia,d.estado,d.idAdministrador,
          COALESCE(rp.nome,rr.nome,'Conta removida') AS reportanteNome,
          COALESCE(rp.nickName,rr.nickName,'—') AS reportanteNickName,
          CASE WHEN d.idPlayer IS NOT NULL THEN 'Player' ELSE 'Responsável' END AS reportanteTipo,
          CASE
            WHEN d.idPlayerDenunciado IS NOT NULL THEN 'Player'
            WHEN d.idResponsavelDenunciado IS NOT NULL THEN 'Responsável'
            WHEN d.idJogo IS NOT NULL THEN 'Jogo'
            WHEN d.idPublicacao IS NOT NULL THEN 'Publicação'
            WHEN d.idComentario IS NOT NULL THEN 'Comentário'
            ELSE 'Alvo indisponível'
          END AS alvoTipo,
          CASE
            WHEN d.idPlayerDenunciado IS NOT NULL THEN d.idPlayerDenunciado
            WHEN d.idResponsavelDenunciado IS NOT NULL THEN d.idResponsavelDenunciado
            WHEN d.idJogo IS NOT NULL THEN d.idJogo
            WHEN d.idPublicacao IS NOT NULL THEN d.idPublicacao
            WHEN d.idComentario IS NOT NULL THEN d.idComentario
            ELSE NULL
          END AS alvoId,
          COALESCE(tp.nome,tr.nome,tj.nome,tpub.nome,LEFT(tc.conteudo,180),'Conteúdo indisponível') AS alvoTitulo,
          COALESCE(tp.nickName,tr.nickName) AS alvoNickName,
          COALESCE(tpub.conteudo,tc.conteudo,tj.descricao) AS alvoConteudo,
          COALESCE(tpub.caminhoArquivo,tc.caminhoArquivo,tj.imagem) AS alvoArquivo,
          COALESCE(jpub.nome,jcom.nome) AS alvoJogoNome,
          COALESCE(rpub.nome,ppub.nome,pcom.nome,rgame.nome) AS alvoAutorNome,
          COALESCE(ad.nome,'—') AS administradorNome
        FROM Denuncia d
        LEFT JOIN Player rp ON rp.idPlayer=d.idPlayer
        LEFT JOIN ResponsavelJogo rr ON rr.idResponsavelJogo=d.idResponsavelJogo
        LEFT JOIN Player tp ON tp.idPlayer=d.idPlayerDenunciado
        LEFT JOIN ResponsavelJogo tr ON tr.idResponsavelJogo=d.idResponsavelDenunciado
        LEFT JOIN Jogo tj ON tj.idJogo=d.idJogo
        LEFT JOIN ResponsavelJogo rgame ON rgame.idResponsavelJogo=tj.idResponsavelJogo
        LEFT JOIN Publicacao tpub ON tpub.idpublicacao=d.idPublicacao
        LEFT JOIN Comentario tc ON tc.idComentario=d.idComentario
        LEFT JOIN Jogo jpub ON jpub.idJogo=tpub.idJogo
        LEFT JOIN Jogo jcom ON jcom.idJogo=(SELECT p2.idJogo FROM Publicacao p2 WHERE p2.idpublicacao=tc.idPublicacao)
        LEFT JOIN ResponsavelJogo rpub ON rpub.idResponsavelJogo=tpub.idResponsavelJogo
        LEFT JOIN Player ppub ON ppub.idPlayer=tpub.idPlayer
        LEFT JOIN Player pcom ON pcom.idPlayer=tc.idPlayer
        LEFT JOIN Administrador ad ON ad.idAdministrador=d.idAdministrador
        ORDER BY CASE d.estado WHEN 'pendente' THEN 0 WHEN 'Aprovada' THEN 1 WHEN 'Recusada' THEN 2 ELSE 3 END, d.dataDenuncia DESC, d.idDenuncia DESC
        """);
  }

  public Map<String,Object> findForUpdate(int reportId) {
    return db.query("SELECT * FROM Denuncia WHERE idDenuncia=? FOR UPDATE", rs -> {
      if (!rs.next()) return null;
      // LinkedCaseInsensitiveMap mantém a leitura correta dos nomes camelCase mesmo
      // quando o PostgreSQL normaliza identificadores sem aspas para minúsculas.
      org.springframework.util.LinkedCaseInsensitiveMap<Object> row =
          new org.springframework.util.LinkedCaseInsensitiveMap<>();
      for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) {
        row.put(rs.getMetaData().getColumnLabel(i), rs.getObject(i));
      }
      return row;
    }, reportId);
  }

  public int updateDecision(int reportId, int administratorId, String state) {
    if (!"Aprovada".equals(state) && !"Recusada".equals(state)) {
      throw new IllegalArgumentException("Decisão de denúncia inválida.");
    }
    return db.update("UPDATE Denuncia SET estado=?,idAdministrador=? WHERE idDenuncia=? AND estado='pendente'",
        state, administratorId, reportId);
  }

  private static void requireReporterColumn(String column) {
    if (!"idPlayer".equals(column) && !"idResponsavelJogo".equals(column)) {
      throw new IllegalArgumentException("Tipo de denunciante inválido.");
    }
  }

  private static void requireTargetColumn(String column) {
    if (!List.of("idPlayerDenunciado", "idResponsavelDenunciado", "idJogo", "idPublicacao", "idComentario").contains(column)) {
      throw new IllegalArgumentException("Tipo de conteúdo denunciado inválido.");
    }
  }
}
