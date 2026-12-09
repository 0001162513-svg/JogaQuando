package com.agendagamer.api.security;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Valida apelidos e nomes completos, bloqueando termos ofensivos e nomes reservados. */
public final class NicknameValidator {
  private NicknameValidator() {}

  private static final Set<String> BLOCKED_WORDS = Set.of(
      "puta", "puto", "putinha", "putaria", "merda", "bosta", "caralho", "cacete",
      "porra", "buceta", "cuzao", "cuzona", "arrombado", "arrombada", "vagabundo",
      "vagabunda", "fdp", "filhodaputa", "fodase", "foda", "desgraca", "corno",
      "viado", "veado", "viadinho", "viadao", "bicha", "boiola", "traveco",
      "sapatao", "sapatona", "nazista", "hitler", "pedofilo", "estuprador", "estupro",
      "racista", "admin", "administrador", "moderador", "moderacao", "suporte",
      "jogaquando"
  );

  private static final Pattern FULL_NAME_PATTERN = Pattern.compile(
      "^\\p{L}+(?:[ ' -]\\p{L}+)+$"
  );
  private static final Pattern NICKNAME_PATTERN = Pattern.compile(
      "^[\\p{L}\\p{N}]+(?:[._-][\\p{L}\\p{N}]+)*$"
  );

  /** Retorna false para apelidos vazios ou que contenham termos proibidos. */
  public static boolean isAllowed(String nickname) {
    if (nickname == null) return false;
    String value = nickname.trim();
    if (value.length() < 3 || value.length() > 40) return false;
    if (!NICKNAME_PATTERN.matcher(value).matches()) return false;
    return !containsBlockedTerm(value);
  }

  /** Exige nome e sobrenome, apenas letras e separadores comuns de nomes. */
  public static boolean isValidFullName(String name) {
    if (name == null) return false;
    String normalizedSpacing = name.trim().replaceAll("\\s+", " ");
    if (normalizedSpacing.length() < 5 || normalizedSpacing.length() > 150) return false;
    if (!FULL_NAME_PATTERN.matcher(normalizedSpacing).matches()) return false;
    return !containsBlockedTerm(normalizedSpacing);
  }

  private static boolean containsBlockedTerm(String input) {
    // Separa palavras em CamelCase: PlayerViado passa a ser "Player Viado".
    String camelSeparated = input.replaceAll("(?<=[a-z])(?=[A-Z])", " ");
    String normalized = Normalizer.normalize(camelSeparated, Normalizer.Form.NFKD)
        .replaceAll("\\p{M}+", "")
        .toLowerCase(Locale.ROOT)
        // Pontos e hífens entre letras não podem esconder termos. Sublinhado continua
        // separando palavras, para que "admin_jq" continue sendo identificado como reservado.
        .replaceAll("(?<=[a-z])[.-]+(?=[a-z])", "");

    String[] tokens = normalized.split("[^a-z0-9]+" );
    StringBuilder separatedLetters = new StringBuilder();
    for (String token : tokens) {
      if (token.isBlank()) continue;
      if (token.matches("[a-z]")) {
        separatedLetters.append(token);
        continue;
      }
      if (containsBlockedToken(separatedLetters.toString())) return true;
      separatedLetters.setLength(0);
      if (containsBlockedToken(token)) return true;
    }
    return containsBlockedToken(separatedLetters.toString());
  }

  private static boolean containsBlockedToken(String rawToken) {
    if (rawToken == null || rawToken.isBlank()) return false;
    // Primeiro tenta decodificar números/símbolos usados no lugar de letras ("v1ad0", "p0rr4").
    String normalized = mapLeet(rawToken);
    String withoutTrailingNumbers = normalized.replaceAll("\\d+$", "");
    if (BLOCKED_WORDS.contains(normalized) || BLOCKED_WORDS.contains(withoutTrailingNumbers)) return true;
    // Também bloqueia termos ofensivos embutidos em apelidos como "playerviado".
    return BLOCKED_WORDS.stream().anyMatch(normalized::contains)
        || BLOCKED_WORDS.stream().anyMatch(withoutTrailingNumbers::contains);
  }

  private static String mapLeet(String value) {
    return value.replace('0', 'o').replace('1', 'i').replace('3', 'e')
        .replace('4', 'a').replace('5', 's').replace('7', 't')
        .replace('@', 'a').replace('$', 's');
  }
}
