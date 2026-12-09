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
import com.agendagamer.api.repository.UserRepository;

class GameServiceAccessTest {
  private GameRepository repository;
  private UserRepository users;
  private GameService service;

  @BeforeEach void setUp() {
    repository = mock(GameRepository.class);
    users = mock(UserRepository.class);
    when(users.isEmailVerified("Player", 1)).thenReturn(true);
    when(users.isEmailVerified("ResponsavelJogo", 8)).thenReturn(true);
    service = new GameService(repository, mock(UploadStorageService.class), users);
  }

  @Test void unverifiedPlayerCanBrowseButCannotFollowGames() {
    User player = player(20);
    when(users.isEmailVerified("Player", 1)).thenReturn(false);

    ApiException error = assertThrows(ApiException.class, () -> service.follow(
        player, 2, new GameDtos.FollowRequest(true)));

    assertEquals(HttpStatus.FORBIDDEN, error.getStatusCode());
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).follow(1, 2, true);
  }

  @Test void unverifiedPlayerCanBrowseCatalogButCannotReactToGamesOrComments() {
    User player = player(20);
    when(users.isEmailVerified("Player", 1)).thenReturn(false);
    when(repository.activeGames()).thenReturn(List.of(Map.of("idJogo", 2, "classificacaoAdulta", "14+")));

    assertEquals(1, service.all(player).size());
    ApiException gameReaction = assertThrows(ApiException.class, () -> service.react(player, 2, "like"));
    ApiException commentReaction = assertThrows(ApiException.class, () -> service.reactComment(player, 3, "like"));

    assertEquals(HttpStatus.FORBIDDEN, gameReaction.getStatusCode());
    assertEquals(HttpStatus.FORBIDDEN, commentReaction.getStatusCode());
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).react(1, 2, "like");
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never()).reactComment(1, 3, "like");
  }

  @Test void unverifiedPlayerCannotPublishOrComment() {
    User player = player(20);
    when(users.isEmailVerified("Player", 1)).thenReturn(false);

    ApiException publishError = assertThrows(ApiException.class, () -> service.createPublication(
        player, 2, "Título", "Conteúdo", (org.springframework.web.multipart.MultipartFile) null));
    ApiException commentError = assertThrows(ApiException.class, () -> service.createComment(
        player, 3, "Comentário", (org.springframework.web.multipart.MultipartFile) null));

    assertEquals(HttpStatus.FORBIDDEN, publishError.getStatusCode());
    assertEquals(HttpStatus.FORBIDDEN, commentError.getStatusCode());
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


  @Test void unverifiedPlayerCanReadGamePublicationsAndComments() {
    User player = player(20);
    when(users.isEmailVerified("Player", 1)).thenReturn(false);
    when(repository.findActive(2)).thenReturn(Map.of("idJogo", 2, "classificacaoAdulta", "14+"));
    when(repository.publications(2)).thenReturn(List.of(Map.of("idpublicacao", 7)));
    when(repository.publicationExistsActive(7)).thenReturn(true);
    when(repository.gameForPublication(7)).thenReturn(Map.of("idJogo", 2, "classificacaoAdulta", "14+"));
    when(repository.comments(7, 1)).thenReturn(List.of(Map.of("idComentario", 12)));

    assertEquals(1, service.publications(2, player).size());
    assertEquals(1, service.comments(7, player).size());
  }

  @Test void unverifiedPlayerCannotEditOrDeletePublicationsOrComments() {
    User player = player(20);
    when(users.isEmailVerified("Player", 1)).thenReturn(false);

    ApiException editPublication = assertThrows(ApiException.class, () -> service.updatePublication(
        player, 7, new GameDtos.PublicationRequest("Título novo", "Texto novo")));
    ApiException deletePublication = assertThrows(ApiException.class, () -> service.deletePublication(player, 7));
    ApiException editComment = assertThrows(ApiException.class, () -> service.updateComment(
        player, 12, new GameDtos.CommentRequest("Comentário atualizado")));
    ApiException deleteComment = assertThrows(ApiException.class, () -> service.deleteComment(player, 12));

    assertEquals(HttpStatus.FORBIDDEN, editPublication.getStatusCode());
    assertEquals(HttpStatus.FORBIDDEN, deletePublication.getStatusCode());
    assertEquals(HttpStatus.FORBIDDEN, editComment.getStatusCode());
    assertEquals(HttpStatus.FORBIDDEN, deleteComment.getStatusCode());
    org.mockito.Mockito.verify(repository, org.mockito.Mockito.never())
        .deletePublication(org.mockito.ArgumentMatchers.anyInt(), org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyInt());
  }

  @Test void unverifiedResponsibleCanStillCreateGames() {
    User responsible = new User("ResponsavelJogo", 8, "dev@email.com", "dev", "Dev", LocalDate.of(1990, 1, 1));
    when(users.isEmailVerified("ResponsavelJogo", 8)).thenReturn(false);
    when(repository.createGame("Novo jogo", null, LocalDate.of(2027, 1, 10), "Ação", "14+",
        java.math.BigDecimal.ZERO, null, "Descrição", 8)).thenReturn(99);

    int createdId = service.createGame(responsible, new GameDtos.GameRequest(
        "Novo jogo", null, "2027-01-10", List.of("Ação"), "14+", java.math.BigDecimal.ZERO, null, "Descrição"));

    assertEquals(99, createdId);
    verify(repository).createGame("Novo jogo", null, LocalDate.of(2027, 1, 10), "Ação", "14+",
        java.math.BigDecimal.ZERO, null, "Descrição", 8);
  }

  private static User player(int age) {
    return new User("Player", 1, "player@email.com", "player", "Player", AgePolicy.today().minusYears(age));
  }
}
