package com.agendagamer.api.dto;

public final class ProfileDtos {
  private ProfileDtos() {}
  public record ProfileUpdate(String nome,String email,String senhaAtual) {}
  public record PreferenceUpdate(Boolean visualizarTodosJogos,Boolean notificacoesApp,Boolean notificacoesEmail) {}
}
