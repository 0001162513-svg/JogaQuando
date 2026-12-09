package com.agendagamer.api.repository;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class GameRepository {
  private final JdbcTemplate db;
  public GameRepository(JdbcTemplate db) { this.db=db; }

  public List<Map<String,Object>> activeGames() {
    // Consultas de leitura não reescrevem contadores ou outros dados existentes.
    return db.queryForList("SELECT j.*,j.idjogo AS \"idJogo\",j.datalancamento AS \"dataLancamento\",j.classificacaoadulta AS \"classificacaoAdulta\",j.idresponsaveljogo AS \"idResponsavelJogo\",r.nome AS \"responsavelNome\",r.nickname AS \"responsavelNickName\" FROM Jogo j JOIN ResponsavelJogo r ON r.idresponsaveljogo=j.idresponsaveljogo WHERE COALESCE(j.estado,'ativo')='ativo' AND COALESCE(r.estado,'ativo')='ativo' ORDER BY j.dataLancamento");
  }
  public Map<String,Object> findActive(int id) {
    return db.queryForList("SELECT j.*,j.idjogo AS \"idJogo\",j.datalancamento AS \"dataLancamento\",j.classificacaoadulta AS \"classificacaoAdulta\",j.idresponsaveljogo AS \"idResponsavelJogo\",r.nome AS \"responsavelNome\",r.nickname AS \"responsavelNickName\" FROM Jogo j JOIN ResponsavelJogo r ON r.idresponsaveljogo=j.idresponsaveljogo WHERE j.idJogo=? AND COALESCE(j.estado,'ativo')='ativo' AND COALESCE(r.estado,'ativo')='ativo'",id).stream().findFirst().orElse(null);
  }
  public List<Map<String,Object>> agenda(int player,LocalDate start,LocalDate end,LocalDate today,int age) {
    return db.queryForList("SELECT j.*,r.nome AS responsavelNome,r.nickName AS responsavelNickName " +
        "FROM Jogo j " +
        "JOIN ResponsavelJogo r ON r.idResponsavelJogo=j.idResponsavelJogo " +
        "JOIN Player p ON p.idPlayer=? " +
        "LEFT JOIN SegueJogo s ON s.idJogo=j.idJogo AND s.idPlayer=p.idPlayer AND s.seguida=true " +
        "WHERE j.dataLancamento BETWEEN ? AND ? AND j.dataLancamento>=? " +
        "AND COALESCE(j.estado,'ativo')='ativo' AND COALESCE(r.estado,'ativo')='ativo' " +
        "AND (COALESCE(p.visualizarTodosJogos,FALSE)=TRUE OR s.idJogo IS NOT NULL) " +
        "AND (j.classificacaoAdulta='14+' OR (j.classificacaoAdulta='16+' AND ? >= 16) " +
        "OR (j.classificacaoAdulta='18+' AND ? >= 18)) " +
        "ORDER BY j.dataLancamento,j.nome",player,start,end,today,age,age);
  }

  /** Agenda do Responsável: todos os jogos ativos da plataforma no período informado. */
  public List<Map<String,Object>> agendaAllForResponsible(LocalDate start,LocalDate end,LocalDate today) {
    return db.queryForList("SELECT j.*,r.nome AS responsavelNome,r.nickName AS responsavelNickName " +
        "FROM Jogo j JOIN ResponsavelJogo r ON r.idResponsavelJogo=j.idResponsavelJogo " +
        "WHERE j.dataLancamento BETWEEN ? AND ? AND j.dataLancamento>=? " +
        "AND COALESCE(j.estado,'ativo')='ativo' AND COALESCE(r.estado,'ativo')='ativo' " +
        "ORDER BY j.dataLancamento,j.nome",start,end,today);
  }

  public int followedGameCount(int player) {
    Integer count=db.queryForObject("SELECT COUNT(*) FROM SegueJogo WHERE idPlayer=? AND seguida=TRUE",Integer.class,player);
    return count==null?0:count;
  }

  public int ownedGameCount(int responsible) {
    Integer count=db.queryForObject("SELECT COUNT(*) FROM Jogo WHERE idResponsavelJogo=? AND COALESCE(estado,'ativo')='ativo'",Integer.class,responsible);
    return count==null?0:count;
  }

  /** Notícias: publicações recentes dos jogos que o Player segue. */
  public List<Map<String,Object>> newsForPlayer(int player,int age) {
    return db.queryForList("SELECT p.idpublicacao,p.nome,p.conteudo,p.caminhoArquivo,p.idJogo, " +
        "j.nome AS jogoNome,j.imagem AS jogoImagem,j.dataLancamento,j.genero,j.classificacaoAdulta, " +
        "COALESCE(r.nome,pl.nome) AS autorNome,COALESCE(r.nickName,pl.nickName) AS autorNickName, " +
        "COALESCE(r.imagem,pl.imagem) AS autorImagem, " +
        "CASE WHEN p.idResponsavelJogo IS NOT NULL THEN 'ResponsavelJogo' ELSE 'Player' END AS autorTipo, " +
        "COALESCE(p.idResponsavelJogo,p.idPlayer) AS autorId " +
        "FROM Publicacao p JOIN Jogo j ON j.idJogo=p.idJogo " +
        "JOIN SegueJogo s ON s.idJogo=j.idJogo AND s.idPlayer=? AND s.seguida=TRUE " +
        "LEFT JOIN ResponsavelJogo r ON r.idResponsavelJogo=p.idResponsavelJogo " +
        "LEFT JOIN Player pl ON pl.idPlayer=p.idPlayer " +
        "WHERE COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo' " +
        "AND (p.idResponsavelJogo IS NULL OR COALESCE(r.estado,'ativo')='ativo') " +
        "AND (p.idPlayer IS NULL OR (COALESCE(pl.estado,'ativo')='ativo' AND p.idPlayer<>?)) " +
        "AND (j.classificacaoAdulta='14+' OR (j.classificacaoAdulta='16+' AND ? >= 16) OR (j.classificacaoAdulta='18+' AND ? >= 18)) " +
        "ORDER BY p.idpublicacao DESC",player,player,age,age);
  }
  public List<Integer> followedGameIds(int player) {
    return db.queryForList("SELECT idJogo FROM SegueJogo WHERE idPlayer=? AND seguida=true",Integer.class,player);
  }
  public List<Map<String,Object>> followedGames(int player) {
    return db.queryForList("SELECT j.*,r.nome AS responsavelNome,r.nickName AS responsavelNickName " +
        "FROM SegueJogo s JOIN Jogo j ON j.idJogo=s.idJogo " +
        "JOIN ResponsavelJogo r ON r.idResponsavelJogo=j.idResponsavelJogo " +
        "WHERE s.idPlayer=? AND s.seguida=TRUE AND COALESCE(j.estado,'ativo')='ativo' " +
        "AND COALESCE(r.estado,'ativo')='ativo' ORDER BY j.dataLancamento,j.nome", player);
  }

  /** Feed da página Notícias: inclui publicações próprias, como na interface JavaScript anterior. */
  public List<Map<String,Object>> newsFeedForPlayer(int player,int age) {
    return db.queryForList("SELECT p.idpublicacao,p.nome,p.conteudo,p.caminhoArquivo,p.idJogo, " +
        "(SELECT COUNT(*) FROM Comentario c WHERE c.idPublicacao=p.idpublicacao AND COALESCE(c.estado,'ativo')='ativo') AS totalComentarios, " +
        "j.nome AS jogoNome,j.imagem AS jogoImagem,j.dataLancamento,j.genero,j.classificacaoAdulta, " +
        "COALESCE(r.nome,pl.nome) AS autorNome,COALESCE(r.nickName,pl.nickName) AS autorNickName, " +
        "COALESCE(r.imagem,pl.imagem) AS autorImagem, " +
        "CASE WHEN p.idResponsavelJogo IS NOT NULL THEN 'ResponsavelJogo' ELSE 'Player' END AS autorTipo, " +
        "COALESCE(p.idResponsavelJogo,p.idPlayer) AS autorId " +
        "FROM Publicacao p JOIN Jogo j ON j.idJogo=p.idJogo " +
        "JOIN SegueJogo s ON s.idJogo=j.idJogo AND s.idPlayer=? AND s.seguida=TRUE " +
        "LEFT JOIN ResponsavelJogo r ON r.idResponsavelJogo=p.idResponsavelJogo " +
        "LEFT JOIN Player pl ON pl.idPlayer=p.idPlayer " +
        "WHERE COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo' " +
        "AND (p.idResponsavelJogo IS NULL OR COALESCE(r.estado,'ativo')='ativo') " +
        "AND (p.idPlayer IS NULL OR COALESCE(pl.estado,'ativo')='ativo') " +
        "AND (j.classificacaoAdulta='14+' OR (j.classificacaoAdulta='16+' AND ? >= 16) OR (j.classificacaoAdulta='18+' AND ? >= 18)) " +
        "ORDER BY p.idpublicacao DESC",player,age,age);
  }

  /** Comentários recentes dos jogos seguidos, usados na página Notícias. */
  public List<Map<String,Object>> newsCommentsForPlayer(int player, int age) {
    return db.queryForList("SELECT c.idComentario,c.idPlayer AS autorId,c.conteudo,c.caminhoArquivo,c.idPublicacao, " +
        "c.curtida,c.deslike,cc.curtida AS reacaoUsuario, " +
        "p.nome AS publicacaoNome,p.idJogo,j.nome AS jogoNome,j.classificacaoAdulta, " +
        "pl.nome AS autorNome,pl.nickName AS autorNickName,pl.imagem AS autorImagem " +
        "FROM Comentario c JOIN Publicacao p ON p.idpublicacao=c.idPublicacao " +
        "JOIN Jogo j ON j.idJogo=p.idJogo " +
        "JOIN SegueJogo s ON s.idJogo=j.idJogo AND s.idPlayer=? AND s.seguida=TRUE " +
        "JOIN Player pl ON pl.idPlayer=c.idPlayer " +
        "LEFT JOIN CurtidaComentario cc ON cc.idComentario=c.idComentario AND cc.idPlayer=? " +
        "WHERE COALESCE(c.estado,'ativo')='ativo' AND COALESCE(p.estado,'ativo')='ativo' " +
        "AND COALESCE(j.estado,'ativo')='ativo' AND COALESCE(pl.estado,'ativo')='ativo' " +
        "AND (j.classificacaoAdulta='14+' OR (j.classificacaoAdulta='16+' AND ? >= 16) " +
        "OR (j.classificacaoAdulta='18+' AND ? >= 18)) " +
        "ORDER BY c.idComentario", player, player, age, age);
  }
  public List<Map<String,Object>> followers(int game) {
    return db.queryForList("SELECT p.idPlayer,p.nickName,p.imagem FROM SegueJogo s JOIN Player p ON p.idPlayer=s.idPlayer WHERE s.idJogo=? AND s.seguida=true AND COALESCE(p.estado,'ativo')='ativo' ORDER BY p.nickName",game);
  }
  public Map<String,String> gameReactions(int player) {
    Map<String,String> result=new HashMap<>();
    db.query("SELECT idJogo,curtida FROM CurtidaJogo WHERE idPlayer=?",rs->{result.put(String.valueOf(rs.getInt("idJogo")),rs.getString("curtida"));},player);
    return result;
  }
  public boolean isFollowing(int player,int game) {
    Integer count=db.queryForObject("SELECT COUNT(*) FROM SegueJogo s JOIN Jogo j ON j.idJogo=s.idJogo WHERE s.idPlayer=? AND s.idJogo=? AND s.seguida=true AND COALESCE(j.estado,'ativo')='ativo'",Integer.class,player,game);
    return count!=null && count>0;
  }
  public boolean isFollowingPublication(int player,int publication) {
    Integer count=db.queryForObject("SELECT COUNT(*) FROM SegueJogo s JOIN Publicacao p ON p.idJogo=s.idJogo JOIN Jogo j ON j.idJogo=p.idJogo WHERE s.idPlayer=? AND p.idpublicacao=? AND s.seguida=true AND COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo'",Integer.class,player,publication);
    return count!=null && count>0;
  }
  public void follow(int player,int game,boolean value) {
    Integer old=db.queryForObject("SELECT COUNT(*) FROM SegueJogo WHERE idPlayer=? AND idJogo=? AND seguida=true",Integer.class,player,game);
    if(value && old!=null && old==0) db.update("UPDATE Jogo SET numeroSeguidores=numeroSeguidores+1 WHERE idJogo=?",game);
    if(!value && old!=null && old>0) db.update("UPDATE Jogo SET numeroSeguidores=GREATEST(0,numeroSeguidores-1) WHERE idJogo=?",game);
    db.update("INSERT INTO SegueJogo(idPlayer,idJogo,seguida) VALUES(?,?,?) ON CONFLICT (idPlayer,idJogo) DO UPDATE SET seguida=EXCLUDED.seguida",player,game,value);
  }
  @Transactional
  public void react(int player,int game,String reaction) {
    if(reaction==null || reaction.isBlank()) db.update("DELETE FROM CurtidaJogo WHERE idPlayer=? AND idJogo=?",player,game);
    else db.update("INSERT INTO CurtidaJogo(idPlayer,idJogo,curtida) VALUES(?,?,?) ON CONFLICT (idPlayer,idJogo) DO UPDATE SET curtida=EXCLUDED.curtida",player,game,reaction);
    // Mantém os contadores da tabela Jogo iguais à quantidade real de reações.
    db.update("UPDATE Jogo SET curtida=(SELECT COUNT(*) FROM CurtidaJogo WHERE idJogo=? AND curtida='like'), deslike=(SELECT COUNT(*) FROM CurtidaJogo WHERE idJogo=? AND curtida='deslike') WHERE idJogo=?",game,game,game);
  }
  public List<Map<String,Object>> publications(int game) {
    return db.queryForList("SELECT p.*,j.nome AS jogoNome,j.imagem AS jogoImagem,j.genero AS genero," +
        "j.classificacaoAdulta AS classificacaoAdulta," +
        "COALESCE(r.nome,pl.nome) AS autorNome,COALESCE(r.nickName,pl.nickName) AS autorNickName," +
        "COALESCE(r.imagem,pl.imagem) AS autorImagem," +
        "CASE WHEN p.idResponsavelJogo IS NOT NULL THEN 'ResponsavelJogo' ELSE 'Player' END AS autorTipo," +
        "COALESCE(p.idResponsavelJogo,p.idPlayer) AS autorId," +
        "(SELECT COUNT(*) FROM Comentario c WHERE c.idPublicacao=p.idpublicacao AND COALESCE(c.estado,'ativo')='ativo') AS totalComentarios " +
        "FROM Publicacao p JOIN Jogo j ON j.idJogo=p.idJogo " +
        "LEFT JOIN ResponsavelJogo r ON r.idResponsavelJogo=p.idResponsavelJogo " +
        "LEFT JOIN Player pl ON pl.idPlayer=p.idPlayer " +
        "WHERE p.idJogo=? AND COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo' " +
        "AND (p.idResponsavelJogo IS NULL OR COALESCE(r.estado,'ativo')='ativo') " +
        "AND (p.idPlayer IS NULL OR COALESCE(pl.estado,'ativo')='ativo') ORDER BY p.idpublicacao DESC",game);
  }
  public List<Map<String,Object>> comments(int publication,int player) {
    return db.queryForList("SELECT c.*,pl.nome AS autorNome,pl.nickName AS autorNickName,pl.idPlayer AS autorId,pl.imagem AS autorImagem,cc.curtida AS reacaoUsuario FROM Comentario c JOIN Player pl ON pl.idPlayer=c.idPlayer LEFT JOIN CurtidaComentario cc ON cc.idComentario=c.idComentario AND cc.idPlayer=? WHERE c.idPublicacao=? AND COALESCE(c.estado,'ativo')='ativo' AND COALESCE(pl.estado,'ativo')='ativo' ORDER BY c.idComentario",player,publication);
  }
  @Transactional
  public void reactComment(int player,int comment,String reaction) {
    if(reaction==null || reaction.isBlank()) db.update("DELETE FROM CurtidaComentario WHERE idPlayer=? AND idComentario=?",player,comment);
    else db.update("INSERT INTO CurtidaComentario(idPlayer,idComentario,curtida) VALUES(?,?,?) ON CONFLICT (idPlayer,idComentario) DO UPDATE SET curtida=EXCLUDED.curtida",player,comment,reaction);
    // Mantém os contadores da tabela Comentario iguais à quantidade real de reações.
    db.update("UPDATE Comentario SET curtida=(SELECT COUNT(*) FROM CurtidaComentario WHERE idComentario=? AND curtida='like'), deslike=(SELECT COUNT(*) FROM CurtidaComentario WHERE idComentario=? AND curtida='deslike') WHERE idComentario=?",comment,comment,comment);
  }

  public int createGame(String name,String publisher,LocalDate date,String genres,String adult,Object price,String image,String description,int owner) {
    org.springframework.jdbc.support.GeneratedKeyHolder keys = new org.springframework.jdbc.support.GeneratedKeyHolder();
    db.update(connection -> {
      java.sql.PreparedStatement statement = connection.prepareStatement(
          "INSERT INTO Jogo(nome,distribuidora,dataLancamento,genero,classificacaoAdulta,preco,imagem,descricao,idResponsavelJogo,estado) " +
          "VALUES(?,?,?,?,?,?,?,?,?,?)",
          java.sql.Statement.RETURN_GENERATED_KEYS);
      statement.setString(1, name);
      statement.setString(2, publisher);
      statement.setDate(3, java.sql.Date.valueOf(date));
      statement.setString(4, genres);
      statement.setString(5, adult);
      if (price == null) statement.setNull(6, java.sql.Types.DECIMAL);
      else if (price instanceof java.math.BigDecimal decimal) statement.setBigDecimal(6, decimal);
      else statement.setBigDecimal(6, new java.math.BigDecimal(price.toString()));
      statement.setString(7, image == null || image.isBlank() ? "jogo.png" : image);
      statement.setString(8, description);
      statement.setInt(9, owner);
      statement.setString(10, "ativo");
      return statement;
    }, keys);
    Number generated = keys.getKey();
    if (generated == null) throw new IllegalStateException("O banco não retornou o ID do jogo criado");
    return generated.intValue();
  }
  public int updateGame(int id,int owner,String name,String publisher,LocalDate date,String genres,String adult,Object price,String description) {
    return db.update("UPDATE Jogo SET nome=?,distribuidora=?,dataLancamento=?,genero=?,classificacaoAdulta=?,preco=?,descricao=? WHERE idJogo=? AND idResponsavelJogo=? AND COALESCE(estado,'ativo')='ativo'",name,publisher,date,genres,adult,price,description,id,owner);
  }
  public int updateGameAsAdmin(int id,String name,String publisher,LocalDate date,String genres,String adult,Object price,String description) {
    return db.update("UPDATE Jogo SET nome=?,distribuidora=?,dataLancamento=?,genero=?,classificacaoAdulta=?,preco=?,descricao=? WHERE idJogo=? AND COALESCE(estado,'ativo')='ativo'",name,publisher,date,genres,adult,price,description,id);
  }
  public String gameImage(int id) {
    return db.queryForList("SELECT imagem FROM Jogo WHERE idJogo=?", String.class, id)
        .stream().findFirst().orElse(null);
  }
  public int updateGameImage(int id,int owner,String image) {
    return db.update("UPDATE Jogo SET imagem=? WHERE idJogo=? AND idResponsavelJogo=? AND COALESCE(estado,'ativo')='ativo'",image,id,owner);
  }
  public int updateGameImageAsAdmin(int id,String image) {
    return db.update("UPDATE Jogo SET imagem=? WHERE idJogo=? AND COALESCE(estado,'ativo')='ativo'",image,id);
  }
  public Map<String,Object> gameForPublication(int publication) {
    return db.queryForList("SELECT j.idJogo,j.classificacaoAdulta FROM Publicacao p " +
        "JOIN Jogo j ON j.idJogo=p.idJogo WHERE p.idpublicacao=? " +
        "AND COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo'", publication)
        .stream().findFirst().orElse(null);
  }

  public Map<String,Object> gameForComment(int comment) {
    return db.queryForList("SELECT j.idJogo,j.classificacaoAdulta FROM Comentario c " +
        "JOIN Publicacao p ON p.idpublicacao=c.idPublicacao JOIN Jogo j ON j.idJogo=p.idJogo " +
        "WHERE c.idComentario=? AND COALESCE(c.estado,'ativo')='ativo' " +
        "AND COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo'", comment)
        .stream().findFirst().orElse(null);
  }

  public boolean publicationExistsActive(int publication) {
    Integer count=db.queryForObject("SELECT COUNT(*) FROM Publicacao p JOIN Jogo j ON j.idJogo=p.idJogo LEFT JOIN ResponsavelJogo r ON r.idResponsavelJogo=p.idResponsavelJogo LEFT JOIN Player pl ON pl.idPlayer=p.idPlayer WHERE p.idpublicacao=? AND COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo' AND (p.idResponsavelJogo IS NULL OR COALESCE(r.estado,'ativo')='ativo') AND (p.idPlayer IS NULL OR COALESCE(pl.estado,'ativo')='ativo')",Integer.class,publication);
    return count!=null && count>0;
  }
  public boolean ownsGame(int game,int owner) {
    Integer count=db.queryForObject("SELECT COUNT(*) FROM Jogo WHERE idJogo=? AND idResponsavelJogo=? AND COALESCE(estado,'ativo')='ativo'",Integer.class,game,owner);
    return count!=null && count>0;
  }
  public List<Map<String,Object>> pendingModerationNotices(int owner) {
    return db.queryForList("SELECT idJogo,nome,justificativa,dataExclusao FROM Jogo " +
        "WHERE idResponsavelJogo=? AND COALESCE(estado,'ativo')='desativo' " +
        "AND COALESCE(avisoModeracaoExibido,FALSE)=FALSE ORDER BY dataExclusao,nome", owner);
  }
  public int acknowledgeModerationNotice(int game,int owner) {
    return db.update("UPDATE Jogo SET avisoModeracaoExibido=TRUE WHERE idJogo=? AND idResponsavelJogo=? " +
        "AND COALESCE(estado,'ativo')='desativo' AND COALESCE(avisoModeracaoExibido,FALSE)=FALSE", game,owner);
  }
  public int deletePublication(int publication,int responsibleOwner) {
    return deletePublication(publication, "idResponsavelJogo", responsibleOwner);
  }

  @Transactional
  public int deletePublication(int publication,String ownerColumn,int ownerId) {
    if (!"idPlayer".equals(ownerColumn) && !"idResponsavelJogo".equals(ownerColumn)) {
      throw new IllegalArgumentException("Tipo de autoria inválido para excluir publicação.");
    }
    Integer owned = db.queryForObject("SELECT COUNT(*) FROM Publicacao WHERE idpublicacao=? AND " + ownerColumn +
        "=? AND COALESCE(estado,'ativo')='ativo'", Integer.class, publication, ownerId);
    if (owned == null || owned == 0) return 0;
    String authorLabel = "idPlayer".equals(ownerColumn) ? "Player" : "responsável";
    db.update("UPDATE Comentario SET estado='desativo',dataExclusao=(CURRENT_DATE + INTERVAL '2 months')::date," +
        "justificativa=? WHERE idPublicacao=? AND COALESCE(estado,'ativo')='ativo'",
        "Publicação excluída pelo " + authorLabel, publication);
    return db.update("UPDATE Publicacao SET estado='desativo',dataExclusao=(CURRENT_DATE + INTERVAL '2 months')::date," +
        "justificativa=? WHERE idpublicacao=? AND " + ownerColumn + "=? AND COALESCE(estado,'ativo')='ativo'",
        "Excluída pelo " + authorLabel, publication, ownerId);
  }
  public List<Map<String,Object>> myPublicationsPlayer(int player) {
    return db.queryForList("SELECT p.idpublicacao,p.nome,p.conteudo,p.caminhoArquivo,p.idJogo,j.nome AS jogoNome,j.classificacaoAdulta,p.idPlayer,p.idResponsavelJogo FROM Publicacao p JOIN Jogo j ON j.idJogo=p.idJogo WHERE p.idPlayer=? AND COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo' ORDER BY p.idpublicacao DESC",player);
  }
  public List<Map<String,Object>> myPublicationsResponsible(int responsible) {
    return db.queryForList("SELECT p.idpublicacao,p.nome,p.conteudo,p.caminhoArquivo,p.idJogo,j.nome AS jogoNome,p.idPlayer,p.idResponsavelJogo FROM Publicacao p JOIN Jogo j ON j.idJogo=p.idJogo WHERE p.idResponsavelJogo=? AND COALESCE(p.estado,'ativo')='ativo' AND COALESCE(j.estado,'ativo')='ativo' ORDER BY p.idpublicacao DESC",responsible);
  }
  public int updatePublicationPlayer(int publication,int player,String title,String content) {
    return db.update("UPDATE Publicacao SET nome=?,conteudo=? WHERE idpublicacao=? AND idPlayer=? AND COALESCE(estado,'ativo')='ativo'",title,content,publication,player);
  }
  public int updatePublicationResponsible(int publication,int responsible,String title,String content) {
    return db.update("UPDATE Publicacao SET nome=?,conteudo=? WHERE idpublicacao=? AND idResponsavelJogo=? AND COALESCE(estado,'ativo')='ativo'",title,content,publication,responsible);
  }
  public void createPublication(String name,String content,String filePath,int game,Integer responsible,Integer player) {
    db.update("INSERT INTO Publicacao(nome,conteudo,caminhoArquivo,idJogo,idResponsavelJogo,idPlayer,estado) VALUES(?,?,?,?,?,?, 'ativo')",name,content,filePath,game,responsible,player);
  }
  public void createComment(String content,String filePath,int publication,int player) {
    db.update("INSERT INTO Comentario(conteudo,caminhoArquivo,idPublicacao,idPlayer,estado) VALUES(?,?,?,?,'ativo')",content,filePath,publication,player);
  }
  public int updateComment(int comment,int player,String content) {
    return db.update("UPDATE Comentario SET conteudo=? WHERE idComentario=? AND idPlayer=? AND COALESCE(estado,'ativo')='ativo'",content,comment,player);
  }
  public int deleteComment(int comment,int player) {
    return db.update("UPDATE Comentario SET estado='desativo',dataExclusao=(CURRENT_DATE + INTERVAL '2 months')::date,justificativa='Excluído pelo autor' WHERE idComentario=? AND idPlayer=? AND COALESCE(estado,'ativo')='ativo'",comment,player);
  }
  @Transactional
  public int deleteGame(int game,int owner) {
    db.update("UPDATE Comentario c SET estado='desativo',dataExclusao=(CURRENT_DATE + INTERVAL '2 months')::date, " +
        "justificativa='Jogo excluído pelo responsável' FROM Publicacao p " +
        "WHERE p.idpublicacao=c.idPublicacao AND p.idJogo=? AND COALESCE(c.estado,'ativo')='ativo'",game);
    db.update("UPDATE Publicacao SET estado='desativo',dataExclusao=(CURRENT_DATE + INTERVAL '2 months')::date,justificativa='Jogo excluído pelo responsável' WHERE idJogo=? AND COALESCE(estado,'ativo')='ativo'",game);
    return db.update("UPDATE Jogo SET estado='desativo',dataExclusao=(CURRENT_DATE + INTERVAL '2 months')::date,justificativa='Excluído pelo responsável',avisoModeracaoExibido=TRUE WHERE idJogo=? AND idResponsavelJogo=? AND COALESCE(estado,'ativo')='ativo'",game,owner);
  }
}
