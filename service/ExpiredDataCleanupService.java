package com.agendagamer.api.service;

import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Exclui fisicamente registros desativados cuja retenção de dois meses terminou. */
@Component
public class ExpiredDataCleanupService {
  private static final Logger log = LoggerFactory.getLogger(ExpiredDataCleanupService.class);
  private final JdbcTemplate db;
  private final UploadStorageService uploads;

  public ExpiredDataCleanupService(JdbcTemplate db, UploadStorageService uploads) {
    this.db = db;
    this.uploads = uploads;
  }

  @Scheduled(cron = "${jogaquando.cleanup-cron:0 0 3 * * *}", zone = "${jogaquando.cleanup-zone:America/Sao_Paulo}")
  @Transactional
  public void deleteExpiredRecords() {
    // Guarda os caminhos antes do DELETE para também remover os arquivos do Storage.
    List<String> expiredFiles = new ArrayList<>();
    expiredFiles.addAll(db.queryForList("SELECT imagem FROM Player WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE AND imagem IS NOT NULL", String.class));
    expiredFiles.addAll(db.queryForList("SELECT imagem FROM Administrador WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE AND imagem IS NOT NULL", String.class));
    expiredFiles.addAll(db.queryForList("SELECT imagem FROM ResponsavelJogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE AND imagem IS NOT NULL", String.class));
    expiredFiles.addAll(db.queryForList("SELECT imagem FROM Jogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE AND imagem IS NOT NULL", String.class));
    expiredFiles.addAll(db.queryForList("SELECT caminhoArquivo FROM Publicacao WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE AND caminhoArquivo IS NOT NULL", String.class));
    expiredFiles.addAll(db.queryForList("SELECT caminhoArquivo FROM Comentario WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE AND caminhoArquivo IS NOT NULL", String.class));

    // As denúncias ficam disponíveis somente durante a retenção de dois meses.
    // As FKs dos alvos usam ON DELETE SET NULL, então removemos antes do hard delete
    // tanto as denúncias diretas quanto as que apontam para publicações/comentários
    // que serão excluídos em cascata com um jogo ou com a conta de seu autor.
    db.update("DELETE FROM Denuncia WHERE " +
        "idComentario IN (" +
          "SELECT c.idComentario FROM Comentario c " +
          "LEFT JOIN Publicacao p ON p.idpublicacao=c.idPublicacao " +
          "LEFT JOIN Jogo j ON j.idJogo=p.idJogo " +
          "WHERE (c.estado='desativo' AND c.dataExclusao<=CURRENT_DATE) " +
          "OR (p.estado='desativo' AND p.dataExclusao<=CURRENT_DATE) " +
          "OR (j.estado='desativo' AND j.dataExclusao<=CURRENT_DATE) " +
          "OR c.idPlayer IN (SELECT idPlayer FROM Player WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE) " +
          "OR p.idPlayer IN (SELECT idPlayer FROM Player WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE) " +
          "OR p.idResponsavelJogo IN (SELECT idResponsavelJogo FROM ResponsavelJogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE) " +
          "OR j.idResponsavelJogo IN (SELECT idResponsavelJogo FROM ResponsavelJogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE)) " +
        "OR idPublicacao IN (" +
          "SELECT p.idpublicacao FROM Publicacao p LEFT JOIN Jogo j ON j.idJogo=p.idJogo " +
          "WHERE (p.estado='desativo' AND p.dataExclusao<=CURRENT_DATE) " +
          "OR (j.estado='desativo' AND j.dataExclusao<=CURRENT_DATE) " +
          "OR p.idPlayer IN (SELECT idPlayer FROM Player WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE) " +
          "OR p.idResponsavelJogo IN (SELECT idResponsavelJogo FROM ResponsavelJogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE) " +
          "OR j.idResponsavelJogo IN (SELECT idResponsavelJogo FROM ResponsavelJogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE)) " +
        "OR idJogo IN (SELECT idJogo FROM Jogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE) " +
        "OR idPlayerDenunciado IN (SELECT idPlayer FROM Player WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE) " +
        "OR idResponsavelDenunciado IN (SELECT idResponsavelJogo FROM ResponsavelJogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE)");

    // SegueJogo não possui ON DELETE CASCADE no modelo original.
    db.update("DELETE FROM SegueJogo WHERE idPlayer IN (SELECT idPlayer FROM Player WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE) " +
        "OR idJogo IN (SELECT idJogo FROM Jogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE) " +
        "OR idJogo IN (SELECT idJogo FROM Jogo WHERE idResponsavelJogo IN (SELECT idResponsavelJogo FROM ResponsavelJogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE))");

    // Registros dependentes são excluídos primeiro para respeitar as chaves estrangeiras.
    db.update("DELETE FROM Comentario WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE");
    db.update("DELETE FROM Publicacao WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE");
    db.update("DELETE FROM Jogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE");
    db.update("DELETE FROM Player WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE");
    db.update("DELETE FROM ResponsavelJogo WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE");
    db.update("DELETE FROM Administrador WHERE estado='desativo' AND dataExclusao<=CURRENT_DATE");

    // A remoção no Storage é separada da transação do banco local; falha vira aviso e não perde a rotina inteira.
    for (String path : expiredFiles) {
      try {
        uploads.delete(path);
      } catch (RuntimeException exception) {
        log.warn("Não foi possível remover arquivo expirado do Storage: {}", path, exception);
      }
    }
  }
}
