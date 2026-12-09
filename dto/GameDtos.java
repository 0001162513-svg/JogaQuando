package com.agendagamer.api.dto;

public final class GameDtos {
  private GameDtos() {}
  public record FollowRequest(boolean seguida) {}
  public record ReactionRequest(String curtida) {}
  // O campo genero recebe a lista selecionada e é gravado no texto separado por vírgulas no PostgreSQL.
  public record GameRequest(String nome, String distribuidora, String dataLancamento, Object genero,
                            String classificacaoAdulta, Object preco, String imagem, String descricao) {}
  public record PublicationRequest(String nome, String conteudo) {}
  public record CommentRequest(String conteudo) {}
  public record ModerationRequest(String estado, String justificativa) {}
}
