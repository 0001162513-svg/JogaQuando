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

    // A remoção no Storage é separada da transação do PostgreSQL; falha vira aviso e não perde a rotina inteira.
    for (String path : expiredFiles) {
      try {
        uploads.delete(path);
      } catch (RuntimeException exception) {
        log.warn("Não foi possível remover arquivo expirado do Storage: {}", path, exception);
      }
    }
  }
}
