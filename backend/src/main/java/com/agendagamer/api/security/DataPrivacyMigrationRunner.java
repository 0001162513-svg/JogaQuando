package com.agendagamer.api.security;

import java.util.List;
import java.util.Map;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Converte automaticamente CPF, e-mails e nascimento antigos para o formato Jasypt. */
@Component
public class DataPrivacyMigrationRunner implements ApplicationRunner {
  private final JdbcTemplate db;
  private final PersonalDataCryptoService crypto;

  public DataPrivacyMigrationRunner(JdbcTemplate db, PersonalDataCryptoService crypto) {
    this.db = db;
    this.crypto = crypto;
  }

  @Override
  public void run(ApplicationArguments args) {
    migrate("Player", "idPlayer", false);
    migrate("Administrador", "idAdministrador", false);
    migrate("ResponsavelJogo", "idResponsavelJogo", true);
  }

  private void migrate(String table, String idColumn, boolean hasCompanyEmail) {
    List<Map<String,Object>> rows = db.queryForList("SELECT " + idColumn + ",cpf,dataNascimento,email" +
        (hasCompanyEmail ? ",emailEmpresarial" : "") + " FROM " + table);
    for (Map<String,Object> row : rows) {
      int id = ((Number) row.get(idColumn)).intValue();
      String cpf = string(row.get("cpf"));
      String birth = string(row.get("dataNascimento"));
      String email = string(row.get("email"));
      if (hasCompanyEmail) {
        String companyEmail = string(row.get("emailEmpresarial"));
        db.update("UPDATE " + table + " SET cpf=?,dataNascimento=?,email=?,emailEmpresarial=? WHERE " + idColumn + "=?",
            crypto.encrypt(cpf), crypto.encrypt(birth), crypto.encrypt(email), crypto.encrypt(companyEmail), id);
      } else {
        db.update("UPDATE " + table + " SET cpf=?,dataNascimento=?,email=? WHERE " + idColumn + "=?",
            crypto.encrypt(cpf), crypto.encrypt(birth), crypto.encrypt(email), id);
      }
    }
  }

  private static String string(Object value) { return value == null ? null : value.toString(); }
}
