package com.agendagamer.api.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import org.junit.jupiter.api.Test;

class ReportRepositoryPostgresMapTest {
  @Test
  void supportsCamelCaseLookupsForPostgresLowercaseColumnLabels() {
    Map<String,Object> row = ReportRepository.newCaseInsensitiveRowMap();
    row.put("iddenuncia", 12);
    row.put("idplayerdenunciado", 34);

    assertEquals(12, row.get("idDenuncia"));
    assertEquals(34, row.get("idPlayerDenunciado"));
  }
}
