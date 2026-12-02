package com.agendagamer.api.security;

/** Regras simples de senha definidas na RN09 e conferência de confirmação. */
public final class PasswordValidator {
  private PasswordValidator() {}

  public static boolean isValid(String password) {
    return password != null
        && password.length() >= 8
        && password.matches(".*[A-Z].*")
        && password.matches(".*[^A-Za-z0-9].*");
  }

  public static boolean confirmationMatches(String password, String confirmation) {
    return password != null && !password.isBlank()
        && confirmation != null && password.equals(confirmation);
  }
}
