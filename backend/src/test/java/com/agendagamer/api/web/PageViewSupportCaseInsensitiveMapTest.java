package com.agendagamer.api.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class PageViewSupportCaseInsensitiveMapTest {

  @Test
  void acceptsDatabaseColumnNamesRegardlessOfCapitalization() {
    Map<String, Object> databaseRow = Map.of(
        "numeroseguidores", 12,
        "classificacaoadulta", "16+",
        "datalancamento", "2026-12-20",
        "idjogo", 7
    );

    Map<String, Object> viewRow = PageViewSupport.caseInsensitiveCopy(databaseRow);

    assertEquals(12, viewRow.get("numeroSeguidores"));
    assertEquals("16+", viewRow.get("classificacaoAdulta"));
    assertEquals("2026-12-20", viewRow.get("dataLancamento"));
    assertEquals(7, viewRow.get("idJogo"));
    assertTrue(viewRow.containsKey("NUMEROSEGUIDORES"));
  }
}
