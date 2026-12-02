package com.agendagamer.api.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import com.agendagamer.api.config.SessionStore.User;
import com.agendagamer.api.dto.GameDtos;
import com.agendagamer.api.exception.ApiException;
import com.agendagamer.api.repository.GameRepository;

class GameServiceAccessTest {
  private GameRepository repository;
  private GameService service;

  @BeforeEach void setUp() {
    repository = mock(GameRepository.class);
    service = new GameService(repository, mock(UploadStorageService.class));
  }

  @Test void playerCanEditOwnPublicationWhenTheGameIsAgeAppropriate() {
    User player = player(20);
    when(repository.gameForPublication(7)).thenReturn(Map.of("idJogo", 2, "classificacaoAdulta", "18+"));
    when(repository.updatePublicationPlayer(7, 1, "Título novo", "Texto novo")).thenReturn(1);

    service.updatePublication(player, 7, new GameDtos.PublicationRequest("Título novo", "Texto novo"));

    verify(repository).updatePublicationPlayer(7, 1, "Título novo", "Texto novo");
  }

  @Test void playerCannotEditPublicationFromAnAgeRestrictedGame() {
    User player = player(16);
    when(repository.gameForPublication(7)).thenReturn(Map.of("idJogo", 2, "classificacaoAdulta", "18+"));

    ApiException error = assertThrows(ApiException.class, () -> service.updatePublication(
        player, 7, new GameDtos.PublicationRequest("Título novo", "Texto novo")));
    assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
  }


  @Test void responsibleCanEditOwnPublication() {
    User responsible = new User("ResponsavelJogo", 8, "dev@email.com", "dev", "Dev", LocalDate.of(1990, 1, 1));
    when(repository.updatePublicationResponsible(7, 8, "Título novo", "Texto novo")).thenReturn(1);

    service.updatePublication(responsible, 7, new GameDtos.PublicationRequest("Título novo", "Texto novo"));

    verify(repository).updatePublicationResponsible(7, 8, "Título novo", "Texto novo");
  }

  @Test void playerCannotEditPublicationOwnedByAnotherPlayer() {
    User player = player(20);
    when(repository.gameForPublication(7)).thenReturn(Map.of("idJogo", 2, "classificacaoAdulta", "14+"));
    when(repository.updatePublicationPlayer(7, 1, "Título novo", "Texto novo")).thenReturn(0);

    ApiException error = assertThrows(ApiException.class, () -> service.updatePublication(
        player, 7, new GameDtos.PublicationRequest("Título novo", "Texto novo")));
    assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
  }

  @Test void administratorCannotUseUserPublicationEditRoute() {
    User admin = new User("Administrador", 1, "admin@email.com", "admin", "Admin", LocalDate.of(1980, 1, 1));
    ApiException error = assertThrows(ApiException.class, () -> service.updatePublication(
        admin, 7, new GameDtos.PublicationRequest("Título novo", "Texto novo")));
    assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
  }

  @Test void playerCannotOpenGameAboveTheirAgeBand() {
    when(repository.findActive(2)).thenReturn(Map.of("idJogo", 2, "classificacaoAdulta", "18+"));
    ApiException error = assertThrows(ApiException.class, () -> service.one(2, player(16)));
    assertEquals(HttpStatus.NOT_FOUND, error.getStatusCode());
  }

  @Test void playerMyPublicationsOnlyReturnsGamesAllowedForTheirAge() {
    when(repository.myPublicationsPlayer(1)).thenReturn(List.of(
        Map.of("idpublicacao", 1, "classificacaoAdulta", "14+"),
        Map.of("idpublicacao", 2, "classificacaoAdulta", "18+")
    ));
    List<Map<String,Object>> visible = service.myPublications(player(16));
    assertEquals(1, visible.size());
    assertEquals(1, visible.get(0).get("idpublicacao"));
  }

  private static User player(int age) {
    return new User("Player", 1, "player@email.com", "player", "Player", AgePolicy.today().minusYears(age));
  }
}
