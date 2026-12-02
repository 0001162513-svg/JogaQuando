package com.agendagamer.api.dto;

public final class GameDtos {
  private GameDtos() {}
  public record FollowRequest(boolean seguida) {}
  public record ReactionRequest(String curtida) {}
  // genero aceita uma String ou uma lista JSON; no PostgreSQL fica armazenado como texto separado por vírgula.
  public record GameRequest(String nome, String distribuidora, String dataLancamento, Object genero,
                            String classificacaoAdulta, Object preco, String imagem, String descricao) {}
  public record PublicationRequest(String nome, String conteudo) {}
  public record CommentRequest(String conteudo) {}
  public record ModerationRequest(String estado, String justificativa) {}
}
