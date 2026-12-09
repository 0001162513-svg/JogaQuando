package com.agendagamer.api.security;

import java.util.Locale;

public final class DocumentValidator {
  private DocumentValidator() {}

  public static String normalizeCpf(String value) {
    return value == null ? "" : value.replaceAll("\\D", "");
  }

  public static String normalizeCnpj(String value) {
    return value == null ? "" : value.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
  }

  public static boolean isValidCpf(String value) {
    if (value == null) return false;
    String raw = value.trim();
    boolean validShape = raw.matches("\\d{11}")
        || raw.matches("\\d{3}\\.\\d{3}\\.\\d{3}-\\d{2}");
    if (!validShape) return false;
    String cpf = normalizeCpf(raw);
    if (!cpf.matches("\\d{11}") || allSame(cpf)) return false;

    int first = digit(cpf.substring(0, 9), 10);
    int second = digit(cpf.substring(0, 9) + first, 11);
    return cpf.charAt(9) - '0' == first && cpf.charAt(10) - '0' == second;
  }

  public static boolean isValidCnpj(String value) {
    if (value == null) return false;
    String raw = value.trim().toUpperCase(Locale.ROOT);
    boolean validShape = raw.matches("[A-Z0-9]{12}\\d{2}")
        || raw.matches("[A-Z0-9]{2}\\.[A-Z0-9]{3}\\.[A-Z0-9]{3}/[A-Z0-9]{4}-\\d{2}");
    if (!validShape) return false;
    String cnpj = normalizeCnpj(raw);
    if (!cnpj.matches("[A-Z0-9]{12}\\d{2}") || allSame(cnpj)) return false;

    int first = cnpjDigit(cnpj.substring(0, 12), new int[]{5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});
    int second = cnpjDigit(cnpj.substring(0, 12) + first,
        new int[]{6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2});
    return cnpj.charAt(12) - '0' == first && cnpj.charAt(13) - '0' == second;
  }

  private static int digit(String value, int initialWeight) {
    int sum = 0;
    for (int i = 0; i < value.length(); i++) sum += (value.charAt(i) - '0') * (initialWeight - i);
    int remainder = sum % 11;
    return remainder < 2 ? 0 : 11 - remainder;
  }

  private static int cnpjDigit(String value, int[] weights) {
    int sum = 0;
    for (int i = 0; i < weights.length; i++) {
      // Receita Federal / SERPRO: ASCII value minus 48 (A=17, B=18, ..., Z=42).
      int characterValue = value.charAt(i) - 48;
      sum += characterValue * weights[i];
    }
    int remainder = sum % 11;
    return remainder < 2 ? 0 : 11 - remainder;
  }

  private static boolean allSame(String value) {
    return value.chars().distinct().count() == 1;
  }
}
