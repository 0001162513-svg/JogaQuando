package com.agendagamer.api.dto;

public final class AuthDtos {
  private AuthDtos() {}
  public record LoginRequest(String email, String senha) {}
  public record PlayerRegistration(String nome, String nickName, String cpf, String dataNascimento,
                                   String email, String senha, String confirmacaoSenha) {}
  public record ResponsibleRegistration(String nome, String nickName, String distribuidora, String cpf,
                                         String cnpj, String dataNascimento, String email,
                                         String emailEmpresarial, String senha, String confirmacaoSenha,
                                         Boolean souDesenvolvedorIndie) {}
  public record PasswordReset(String email, String chaveRecuperacao, String novaSenha,
                              String confirmacaoSenha) {}
  public record EmailRequest(String email) {}
  public record PasswordResetWithToken(String email, String token, String novaSenha,
                                       String confirmacaoSenha) {}
  public record TokenRequest(String token) {}
}
