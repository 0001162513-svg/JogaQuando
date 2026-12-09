package com.agendagamer.api.web;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.DayOfWeek;
import java.time.temporal.TemporalAdjusters;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Comparator;
import java.util.stream.Collectors;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.service.AgePolicy;
import com.agendagamer.api.service.GameService;

/** Página de agenda: prepara o mês e distribui os lançamentos pelas semanas. */
@Controller
public class AgendaPageController {
  private final GameService games;
  private final PageSessionService sessions;
  private final PageViewSupport view;

  public AgendaPageController(GameService games, PageSessionService sessions, PageViewSupport view) {
    this.games = games;
    this.sessions = sessions;
    this.view = view;
  }

  @GetMapping("/agenda")
  public String agenda(HttpSession session, Model model) {
    User user = sessions.current(session);
    YearMonth month = YearMonth.now(ZoneId.of("America/Sao_Paulo"));
    LocalDate start = month.atDay(1);
    LocalDate end = month.atEndOfMonth();
    List<Map<String,Object>> source = loadMonthGames(user, month);

    List<Map<String,Object>> prepared = view.prepareGames(source, user);
    List<AgendaWeek> weeks = new ArrayList<>();
    List<DayMarker> dias = new ArrayList<>();
    Locale ptBr = Locale.forLanguageTag("pt-BR");

    // A régua e os grupos seguem semanas reais: segunda-feira até domingo.
    // O primeiro/último grupo pode ser parcial quando o mês começa ou termina no meio da semana.
    for (int day = 1; day <= month.lengthOfMonth(); day++) {
      LocalDate date = month.atDay(day);
      final LocalDate markerDate = date;
      String weekDay = date.getDayOfWeek().getDisplayName(java.time.format.TextStyle.SHORT, ptBr)
          .replace(".", "");
      List<AgendaGameMarker> dayGames = prepared.stream()
          .filter(game -> markerDate.equals(asDate(game.get("dataLancamento"))))
          .map(game -> new AgendaGameMarker(
              PageViewSupport.integer(game.get("idJogo")),
              PageViewSupport.value(game.get("nome")),
              PageViewSupport.value(game.get("imagemExibicao")),
              PageViewSupport.value(game.get("generoLegivel")),
              PageViewSupport.value(game.get("precoLegivel")),
              PageViewSupport.truthy(game.get("seguido"))))
          .toList();
      dias.add(new DayMarker(day, weekDay, dayGames, date.getDayOfWeek() == DayOfWeek.MONDAY));
    }

    LocalDate firstWeekStart = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    int weekNumber = 1;
    for (LocalDate weekStart = firstWeekStart; !weekStart.isAfter(end); weekStart = weekStart.plusWeeks(1)) {
      LocalDate weekEnd = weekStart.plusDays(6);
      LocalDate visibleStart = weekStart.isBefore(start) ? start : weekStart;
      LocalDate visibleEnd = weekEnd.isAfter(end) ? end : weekEnd;
      List<Map<String,Object>> weekGames = prepared.stream().filter(game -> {
        LocalDate date = asDate(game.get("dataLancamento"));
        return date != null && !date.isBefore(visibleStart) && !date.isAfter(visibleEnd);
      }).toList();
      weeks.add(new AgendaWeek(weekNumber++,
          visibleStart.getDayOfMonth() + " a " + visibleEnd.getDayOfMonth(), weekGames));
    }

    model.addAttribute("usuario", user);
    boolean mostrarTodosJogos = false;
    if (user != null && "Player".equals(user.type())) {
      Map<String,Object> profile = view.profile(user);
      mostrarTodosJogos = PageViewSupport.truthy(profile.get("visualizarTodosJogos"));
    }
    model.addAttribute("mostrarTodosJogos", mostrarTodosJogos);
    model.addAttribute("mesLegivel", month.atDay(1).format(
        DateTimeFormatter.ofPattern("MMMM 'de' yyyy", Locale.forLanguageTag("pt-BR"))));
    model.addAttribute("semanas", weeks);
    model.addAttribute("dias", dias);
    model.addAttribute("totalJogos", prepared.size());
    model.addAttribute("agendaAssinatura", signature(month, source));
    return "player/agenda";
  }

  /** Consulta leve usada pelo navegador para perceber mudanças de data sem recarregar a cada intervalo. */
  @GetMapping(value = "/agenda/estado", produces = "application/json")
  @ResponseBody
  public Map<String,String> agendaState(HttpSession session) {
    User user = sessions.require(session);
    YearMonth month = YearMonth.now(ZoneId.of("America/Sao_Paulo"));
    return Map.of("assinatura", signature(month, loadMonthGames(user, month)));
  }

  private List<Map<String,Object>> loadMonthGames(User user, YearMonth month) {
    LocalDate start = month.atDay(1);
    LocalDate end = month.atEndOfMonth();
    if (user != null) return games.agenda(user, start, end);
    return games.all(null).stream().filter(game -> {
      LocalDate date = asDate(game.get("dataLancamento"));
      return date != null && !date.isBefore(AgePolicy.today())
          && !date.isBefore(start) && !date.isAfter(end);
    }).toList();
  }

  private static String signature(YearMonth month, List<Map<String,Object>> source) {
    String rows = source.stream()
        .map(game -> String.join(":",
            String.valueOf(game.get("idJogo")),
            String.valueOf(game.get("dataLancamento")),
            String.valueOf(game.get("nome")),
            String.valueOf(game.get("genero")),
            String.valueOf(game.get("preco")),
            String.valueOf(game.get("seguido"))))
        .sorted(Comparator.naturalOrder())
        .collect(Collectors.joining("|"));
    return month + "|" + rows;
  }

  private static LocalDate asDate(Object value) {
    if (value instanceof LocalDate date) return date;
    if (value == null) return null;
    try { return LocalDate.parse(value.toString().substring(0, 10)); }
    catch (RuntimeException ignored) { return null; }
  }

  public record AgendaWeek(int numero, String intervalo, List<Map<String,Object>> jogos) {}
  public record AgendaGameMarker(int idJogo, String nome, String imagemExibicao,
                                 String generoLegivel, String precoLegivel, boolean seguido) {}
  public record DayMarker(int dia, String diaSemana, List<AgendaGameMarker> jogos, boolean inicioSemana) {}
}
