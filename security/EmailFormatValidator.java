package com.agendagamer.api.security;

import java.util.regex.Pattern;

/**
 * Valida somente a estrutura comum de um endereço de e-mail.
 * Não consulta DNS, MX ou a existência da caixa postal.
 */
public final class EmailFormatValidator {
  private static final Pattern LOCAL_PART = Pattern.compile(
      "^[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\\.[A-Za-z0-9!#$%&'*+/=?^_`{|}~-]+)*$");
  private static final Pattern DOMAIN_LABEL = Pattern.compile(
      "^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?$");
  private static final Pattern TOP_LEVEL_DOMAIN = Pattern.compile("^[A-Za-z]{2,63}$");

  private EmailFormatValidator() { }

  public static boolean isValid(String value) {
    if (value == null) return false;
    String email = value.trim();
    if (email.isEmpty() || email.length() > 254) return false;

    int at = email.indexOf('@');
    if (at <= 0 || at != email.lastIndexOf('@')) return false;

    String local = email.substring(0, at);
    String domain = email.substring(at + 1);
    if (local.length() > 64 || !LOCAL_PART.matcher(local).matches() || domain.length() > 253) return false;

    String[] labels = domain.split("\\.", -1);
    if (labels.length < 2 || !TOP_LEVEL_DOMAIN.matcher(labels[labels.length - 1]).matches()) return false;
    for (String label : labels) {
      if (label.length() > 63 || !DOMAIN_LABEL.matcher(label).matches()) return false;
    }
    return true;
  }
}
