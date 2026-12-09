# Auditoria funcional — versão Thymeleaf / PostgreSQL

## Objetivo da comparação

A comparação considera a versão antiga publicada em `main` (SPA com HTML estático e JavaScript) e o pacote Thymeleaf que serviu de base para esta migração. A intenção é manter as funcionalidades de negócio existentes, trocar a camada de apresentação por páginas renderizadas no servidor e acrescentar EmailJS e denúncias.

## Funcionalidades antigas localizadas e preservadas na versão nova

| Área | Funcionalidades verificadas no código | Implementação na versão nova |
|---|---|---|
| Conta | Login, logout, cadastro Player/Responsável e verificação de e-mail | Controllers de autenticação, serviços e templates Thymeleaf |
| Recuperação | Recuperação por chave, redefinição de senha e exibição inicial da chave de recuperação | `AuthService`, `ProfilePageController` e templates de autenticação/perfil |
| Perfil | Perfil próprio e público, avatar, edição de dados e preferências | `ProfilePageController` e templates de perfil |
| Agenda | Agenda mensal, filtros por período, opção de visualizar todos os jogos e regras de idade | `AgendaPageController`, `GameService` e `GameRepository` |
| Catálogo | Listagem, busca/filtros, detalhes de jogos e classificação indicativa | `GamePageController` e templates de jogos |
| Follows | Seguir/deixar de seguir jogos, lista de follows e seguidores | `GameService`, `GameRepository` e páginas Thymeleaf |
| Reações | Curtir/descurtir jogos e comentários, com contadores | `GameRepository` e serviços de comunidade |
| Notícias | Feed de jogos seguidos, notícias, filtros, avisos de novas publicações e contador | `CommunityPageController`, `NotificationPageController` e JavaScript reduzido de interface |
| Publicações | Criar, listar, editar e excluir publicações próprias; anexos | `CommunityPageController`, `GameService` e templates de publicações |
| Comentários | Criar, editar, excluir, anexar mídia e reagir a comentários; controle de follow para comentar | `CommunityPageController`, `GameService` e templates de discussão |
| Responsável | Criar, editar e excluir jogos próprios; editar descrição, gêneros e imagem; publicar conteúdo | `ResponsiblePageController`, `GameService` e templates de Responsável |
| Administração | Moderação de Player, Responsável, jogos, publicações e comentários; justificativas e histórico temporário | `ModerationPageController`, `ModerationService` e `ModerationRepository` |
| Arquivos | Fotos, capas e anexos armazenados no provedor configurado | `UploadStorageService`, com opção local e Supabase Storage |

## Funcionalidades acrescentadas na versão nova

- Envio transacional de confirmação de e-mail e recuperação de conta pelo EmailJS, chamado pelo Java.
- Fluxo de cadastro sem exibir o código de confirmação quando o e-mail não é enviado. O token não é enviado ao HTML nem devolvido pela resposta pública da API.
- Denúncias de perfis, jogos, publicações e comentários, com análise administrativa.
- Regras de denúncia: somente contas com e-mail confirmado, bloqueio de denúncia do próprio conteúdo, prevenção de duplicatas e limite de três denúncias pendentes por denunciante.

## Diferenças de comportamento que não representam perda de regra de negócio

- A versão antiga era uma SPA: muitas ações atualizavam o DOM sem recarregar a página. A versão Thymeleaf usa navegação e formulários tradicionais do Spring MVC; algumas ações recarregam a página após a resposta do servidor.
- O JavaScript foi reduzido, não removido. Ele continua responsável por interações de interface como menu móvel, alternância de tema, máscaras, prévias, modais e avisos/notificações no navegador. Validações, autorização e regras de negócio permanecem no backend Java.
- A preferência de notificação por e-mail continua armazenada, mas o envio automático de avisos gerais de novas publicações não foi incluído no escopo do EmailJS. O EmailJS nesta versão atende confirmação de e-mail e recuperação de conta.

## PostgreSQL / Supabase

- O projeto está configurado para Java 26, Spring Boot 4.2.0 e driver PostgreSQL.
- As consultas de persistência foram adaptadas de MySQL para PostgreSQL: `ON CONFLICT`, `RETURNING`, intervalos de data e `UPDATE ... FROM`.
- `Jogo.genero`, que usava o tipo MySQL `SET`, passou a `VARCHAR(255)`; o Java continua validando os gêneros permitidos e armazena a seleção separada por vírgulas.
- O script de demonstração contém dez tabelas e dois índices para denúncias. A tabela `Denuncia` já foi adicionada ao Supabase pelo usuário; o script completo é destrutivo e não deve ser executado no banco atual se houver dados a preservar.
- Não foi acrescentada tabela de histórico de notificações nem coluna nova às nove tabelas originais nesta conversão.

## Resultado e limites desta auditoria

Na comparação estática de controllers, serviços, repositórios, templates e funções da antiga interface, não identifiquei perda das principais funcionalidades de negócio listadas acima. A versão nova reúne as funcionalidades antigas e acrescenta EmailJS e denúncias.

Esta conclusão é uma auditoria estática, não uma certificação de funcionamento em produção. O pacote contém 15 classes de teste automatizado. O ambiente de preparação disponível não tem JDK 26, Maven, Docker nem PostgreSQL; por isso não foi possível executar `mvn test`, construir a imagem Docker ou validar a conexão real com o Supabase nesta sessão. A validação final deve ocorrer em ambiente com JDK 26 e no serviço de testes do Render antes do merge na `main`.

## Documentação acadêmica

`Documentacao-AgendaGamer.pdf` foi deliberadamente excluído desta cópia e deve permanecer fora do repositório GitHub, conforme solicitado.
