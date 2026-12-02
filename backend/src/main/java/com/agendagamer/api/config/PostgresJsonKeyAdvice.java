package com.agendagamer.api.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * PostgreSQL normaliza identificadores SQL sem aspas para minúsculas.
 * Esta classe conserva os nomes camelCase que a interface antiga já utiliza.
 */
@ControllerAdvice
public class PostgresJsonKeyAdvice implements ResponseBodyAdvice<Object> {
  private static final Map<String,String> KEYS = Map.ofEntries(
      Map.entry("idplayer", "idPlayer"),
      Map.entry("idadministrador", "idAdministrador"),
      Map.entry("idresponsaveljogo", "idResponsavelJogo"),
      Map.entry("idjogo", "idJogo"),
      Map.entry("idcomentario", "idComentario"),
      Map.entry("nickname", "nickName"),
      Map.entry("datanascimento", "dataNascimento"),
      Map.entry("datalancamento", "dataLancamento"),
      Map.entry("emailempresarial", "emailEmpresarial"),
      Map.entry("chaverecuperacao", "chaveRecuperacao"),
      Map.entry("visualizartodosjogos", "visualizarTodosJogos"),
      Map.entry("notificacoesapp", "notificacoesApp"),
      Map.entry("notificacoesemail", "notificacoesEmail"),
      Map.entry("emailverificado", "emailVerificado"),
      Map.entry("chaverecuperacaoexibida", "chaveRecuperacaoExibida"),
      Map.entry("tokentipo", "tokenTipo"),
      Map.entry("tokenvalidade", "tokenValidade"),
      Map.entry("dataexclusao", "dataExclusao"),
      Map.entry("classificacaoadulta", "classificacaoAdulta"),
      Map.entry("numeroseguidores", "numeroSeguidores"),
      Map.entry("avisomoderacaoexibido", "avisoModeracaoExibido"),
      Map.entry("caminhoarquivo", "caminhoArquivo"),
      Map.entry("responsavelnome", "responsavelNome"),
      Map.entry("responsavelnickname", "responsavelNickName"),
      Map.entry("jogonome", "jogoNome"),
      Map.entry("jogoimagem", "jogoImagem"),
      Map.entry("autornome", "autorNome"),
      Map.entry("autornickname", "autorNickName"),
      Map.entry("autorimagem", "autorImagem"),
      Map.entry("autortipo", "autorTipo"),
      Map.entry("autorid", "autorId"),
      Map.entry("publicacaonome", "publicacaoNome"),
      Map.entry("reacaousuario", "reacaoUsuario"),
      Map.entry("tiporegistro", "tipoRegistro"),
      Map.entry("idregistro", "idRegistro")
  );

  @Override
  public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
    return true;
  }

  @Override
  public Object beforeBodyWrite(Object body, MethodParameter returnType, MediaType selectedContentType,
                                Class<? extends HttpMessageConverter<?>> selectedConverterType,
                                ServerHttpRequest request, ServerHttpResponse response) {
    return normalize(body);
  }

  private Object normalize(Object value) {
    if (value instanceof Map<?,?> map) {
      Map<String,Object> result = new LinkedHashMap<>();
      map.forEach((key, item) -> {
        String original = String.valueOf(key);
        String normalized = KEYS.getOrDefault(original.toLowerCase(Locale.ROOT), original);
        result.put(normalized, normalize(item));
      });
      return result;
    }
    if (value instanceof List<?> list) {
      return list.stream().map(this::normalize).toList();
    }
    return value;
  }
}
