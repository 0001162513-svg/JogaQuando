package com.agendagamer.api.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Component;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.repository.GameRepository;
import com.agendagamer.api.repository.UserRepository;
import com.agendagamer.api.security.PersonalDataCryptoService;
import com.agendagamer.api.service.AgePolicy;

/** Prepara dados de apresentação sem colocar regras de negócio no HTML. */
@Component
public class PageViewSupport {
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
  private final UserRepository users;
  private final GameRepository games;
  private final PersonalDataCryptoService personalData;

  public PageViewSupport(UserRepository users, GameRepository games, PersonalDataCryptoService personalData) {
    this.users = users;
    this.games = games;
    this.personalData = personalData;
  }

  public Map<String,Object> profile(User user) {
    String table = table(user.type());
    String pk = pk(user.type());
    Map<String,Object> row = users.findById(table, pk, user.id());
    if (row == null) return Map.of();

    Map<String,Object> data = new HashMap<>(row);
    data.put("id", user.id());
    data.put("tipo", user.type());
    data.put("email", personalData.decrypt(value(row.get("email"))));
    String birth = personalData.decrypt(value(row.get("dataNascimento")));
    data.put("dataNascimentoLegivel", birth);
    data.put("faixaEtaria", birth == null || birth.isBlank()
        ? "Não informada" : AgePolicy.ageBand(LocalDate.parse(birth)));
    data.put("imagemExibicao", image(row.get("imagem"), "/assets/icons/player-default-v2.png"));
    data.put("emailVerificado", truthy(row.get("emailVerificado")));
    boolean firstLogin = truthy(row.get("emailVerificado"));
    firstLogin = firstLogin && !truthy(row.get("chaveRecuperacaoExibida"));
    data.put("primeiroLogin", firstLogin);
    if (firstLogin) data.put("chaveRecuperacao", row.get("chaveRecuperacao"));
    if ("Player".equals(user.type())) {
      data.put("jogosSeguidos", games.followedGameIds(user.id()));
    }
    return data;
  }

  public List<Map<String,Object>> prepareGames(List<Map<String,Object>> source, User user) {
    Set<Integer> followed = new HashSet<>();
    if (user != null && "Player".equals(user.type())) followed.addAll(games.followedGameIds(user.id()));
    Map<String,String> reactions = user != null && "Player".equals(user.type())
        ? games.gameReactions(user.id()) : Map.of();
    List<Map<String,Object>> result = new ArrayList<>();
    for (Map<String,Object> original : source) {
      Map<String,Object> game = new HashMap<>(original);
      // O PostgreSQL converte identificadores não delimitados para minúsculas.
      // Normaliza os nomes usados pelas telas mesmo quando o driver retorna
      // as chaves originais em minúsculas, sem alterar qualquer dado do banco.
      copyIfMissing(game, "idJogo", "idjogo");
      copyIfMissing(game, "dataLancamento", "datalancamento");
      copyIfMissing(game, "classificacaoAdulta", "classificacaoadulta");
      copyIfMissing(game, "idResponsavelJogo", "idresponsaveljogo");
      if (game.get("classificacaoAdulta") == null) game.put("classificacaoAdulta", "14+");
      game.put("imagemExibicao", image(game.get("imagem"), "/assets/icons/game-default.png"));
      Object launchDate = game.get("dataLancamento");
      if (launchDate instanceof java.sql.Date sqlDate) {
        launchDate = sqlDate.toLocalDate();
        game.put("dataLancamento", launchDate);
      }
      if (launchDate instanceof LocalDate date) {
        game.put("dataLancamentoIso", date.toString());
        game.put("dataLancamentoDia", date.format(DateTimeFormatter.ofPattern("dd")));
        game.put("dataLancamentoMesCurto", date.getMonth().getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("pt-BR")).replace(".", ""));
        game.put("dataLancamentoDiaSemana", date.getDayOfWeek().getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("pt-BR")).replace(".", ""));
      }
      game.put("generoLegivel", formatGenres(game.get("genero")));
      game.put("dataLancamentoLegivel", formatDate(game.get("dataLancamento")));
      game.put("precoLegivel", formatPrice(game.get("preco")));
      int id = integer(game.get("idJogo"));
      game.put("seguido", followed.contains(id));
      if (user != null && "Player".equals(user.type())) {
        game.put("reacaoUsuario", reactions.get(String.valueOf(id)));
      }
      result.add(game);
    }
    return result;
  }

  private static void copyIfMissing(Map<String,Object> values, String expectedKey, String databaseKey) {
    if (values.get(expectedKey) == null && values.get(databaseKey) != null) {
      values.put(expectedKey, values.get(databaseKey));
    }
  }

  public static String formatDate(Object value) {
    if (value instanceof LocalDate date) return date.format(DATE);
    if (value == null) return "Data não informada";
    try { return LocalDate.parse(value.toString().substring(0, 10)).format(DATE); }
    catch (RuntimeException ignored) { return value.toString(); }
  }

  public static String formatGenres(Object value) {
    if (value == null) return "Não informado";
    if (value instanceof Iterable<?> values) {
      List<String> parts = new ArrayList<>();
      for (Object item : values) if (item != null && !item.toString().isBlank()) parts.add(item.toString().trim());
      return parts.isEmpty() ? "Não informado" : String.join(" · ", parts);
    }
    if (value.getClass().isArray()) {
      List<String> parts = new ArrayList<>();
      int length = java.lang.reflect.Array.getLength(value);
      for (int i = 0; i < length; i++) { Object item = java.lang.reflect.Array.get(value, i); if (item != null && !item.toString().isBlank()) parts.add(item.toString().trim()); }
      return parts.isEmpty() ? "Não informado" : String.join(" · ", parts);
    }
    String text = value.toString().trim();
    return text.isBlank() ? "Não informado" : java.util.Arrays.stream(text.split(","))
        .map(String::trim).filter(part -> !part.isBlank()).collect(java.util.stream.Collectors.joining(" · "));
  }

  public static String formatPrice(Object value) {
    if (value == null || value.toString().isBlank()) return "A definir";
    try {
      BigDecimal price = new BigDecimal(value.toString());
      if (price.compareTo(BigDecimal.ZERO) == 0) return "Grátis";
      return "R$ " + price.setScale(2, java.math.RoundingMode.HALF_UP).toString().replace('.', ',');
    } catch (RuntimeException ignored) { return value.toString(); }
  }

  public static String value(Object value) { return value == null ? "" : value.toString(); }
  public static int integer(Object value) { return value instanceof Number n ? n.intValue() : 0; }
  public static boolean truthy(Object value) {
    return Boolean.TRUE.equals(value) || "1".equals(String.valueOf(value)) || "true".equalsIgnoreCase(String.valueOf(value));
  }
  public static String image(Object value, String fallback) {
    String path = value == null ? "" : value.toString().trim();
    String normalized = path.replace('\\', '/').toLowerCase(Locale.ROOT);
    String fileName = normalized.substring(normalized.lastIndexOf('/') + 1);
    // Caminhos antigos de avatar padrão são convertidos em tempo de leitura,
    // sem atualizar registros ou alterar o banco de dados.
    if (path.isBlank() || fileName.startsWith("player-default")
        || Set.of("jogo.png", "player.png", "dev.png", "adm.png", "default-avatar.png").contains(fileName)) return fallback;
    if (path.startsWith("http://") || path.startsWith("https://") || path.startsWith("/")) return path;
    return fallback;
  }

  public static String table(String type) {
    return switch (type) {
      case "Player", "ResponsavelJogo", "Administrador" -> type;
      default -> throw new IllegalArgumentException("Tipo de usuário inválido");
    };
  }
  public static String pk(String type) {
    return switch (type) {
      case "Player" -> "idPlayer";
      case "ResponsavelJogo" -> "idResponsavelJogo";
      case "Administrador" -> "idAdministrador";
      default -> throw new IllegalArgumentException("Tipo de usuário inválido");
    };
  }
}
