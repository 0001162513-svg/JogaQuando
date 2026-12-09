# Guia de arquitetura do JogaQuando

Este documento explica, em linguagem simples, como a versão Thymeleaf do JogaQuando foi organizada e qual é o papel de cada tecnologia.

## 1. Visão geral

O projeto é uma aplicação web Java. O navegador solicita uma página, o Spring Boot recebe a solicitação, o Java consulta os serviços e o banco de dados e o Thymeleaf preenche o HTML. O navegador recebe a página pronta e o CSS controla sua aparência. O backend está configurado para Java 26 no `pom.xml`; a lógica é compartilhada pelos layouts desktop e mobile.

```text
Navegador
  │
  │ solicita uma página ou envia um formulário
  ▼
Spring Boot + Spring MVC (Java)
  │
  ├── Controller: recebe a solicitação e escolhe o que fazer
  ├── Service: executa as regras de negócio
  ├── Repository: conversa com o PostgreSQL
  └── Thymeleaf: preenche o HTML com os dados
  │
  ▼
PostgreSQL no Supabase (schema public; base gerenciada pelo Supabase)

A resposta volta como HTML para o navegador.
Bootstrap + CSS controlam a apresentação visual.
```

## 2. O que cada tecnologia faz?

### Java

É a linguagem principal do back-end. O Java executa as validações definitivas, verifica permissões, aplica regras de negócio, processa uploads, chama os repositórios e coordena as operações. Por exemplo: o Java verifica se um Player segue o jogo antes de permitir que ele publique ou comente.

### Spring Boot

É o framework Java que prepara a aplicação web. Ele inicia o servidor, configura os componentes e integra o Spring MVC, o acesso ao banco e o Thymeleaf. Você executa a classe principal e o Spring Boot inicia o sistema.

### Spring MVC

Recebe URLs, métodos HTTP e formulários. Um controller associa uma rota, como `/agenda`, a um método Java. Esse método prepara as informações para a página e retorna o nome do template a ser exibido.

### Thymeleaf

É o mecanismo de templates HTML integrado ao Spring Boot. Ele permite que o Java envie dados para a página e que o HTML os apresente.

Exemplo:

```html
<h1 th:text="${jogo.nome}">Nome do jogo</h1>
```

O Java coloca o jogo no Model com o nome `jogo`. Quando o Thymeleaf processa o template, ele substitui o conteúdo pelo nome real. Se o nome for `Neon Drift`, o navegador recebe:

```html
<h1>Neon Drift</h1>
```

Outras instruções úteis:

- `th:each`: repete um trecho para cada elemento de uma lista.
- `th:if`: mostra um elemento somente quando a condição for verdadeira.
- `th:href`: monta um link usando uma rota do sistema.
- `th:action`: monta o destino de um formulário.
- `th:value`: preenche o valor de um campo.
- `th:text`: coloca texto de forma segura dentro de um elemento.

Thymeleaf não é JavaScript e não executa no navegador. Ele processa os templates no servidor, junto com a aplicação Java.

### HTML

Define a estrutura do que aparece na página: títulos, textos, imagens, links, botões, formulários, tabelas e cartões.

### Bootstrap

É um conjunto de estilos CSS e componentes visuais prontos para HTML. Nesta versão, o Bootstrap foi adicionado como dependência Maven (WebJar) e o projeto importa seu arquivo CSS.

Ele ajuda com:

- grades e colunas responsivas;
- espaçamentos e alinhamentos;
- formulários;
- tabelas;
- botões e utilitários visuais.

Bootstrap não é Java, não substitui Spring Boot e não acessa o banco. Ele melhora a apresentação dos elementos HTML.

**Importante:** nesta versão foi incluído apenas o CSS do Bootstrap. O arquivo JavaScript do Bootstrap não é carregado. Assim, os formulários tradicionais não dependem dos componentes JS do Bootstrap.

### CSS próprio

O Bootstrap fornece estilos gerais; `static/css/site.css` mantém a identidade visual original do JogaQuando, incluindo paleta, cartões, agenda, navegação e estilos específicos.

As transições e animações visuais ficam principalmente no CSS. Por exemplo, `transition` suaviza uma mudança de tamanho ou posição, enquanto `@keyframes` permite definir uma animação por etapas.

### JavaScript

O antigo `index.html` concentrava grande parte da interface em uma aplicação JavaScript que atualizava o DOM e chamava a API. Na versão Thymeleaf, as páginas são renderizadas pelo servidor e os formulários enviam os dados diretamente aos controllers Java.

As páginas Thymeleaf não usam blocos de script inline nem handlers como `onclick`. Foram mantidos dois arquivos externos pequenos: `static/js/theme-init.js` identifica a preferência do sistema operacional e aplica o tema antes da primeira pintura; `static/js/site.js` controla o drawer lateral em telas móveis, a navegação responsiva, alternância de tema, switches, máscaras de CPF/CNPJ, prévias de imagens, diálogos de confirmação e verificação periódica de novas publicações. O JavaScript não é autoridade sobre regras de negócio; as validações definitivas continuam no Java.

A verificação de novas publicações consulta `/notificacoes/novas` ao abrir a página, a cada 45 segundos e quando a aba volta a ficar visível. Ela respeita a preferência `notificacoesApp`, mostra um contador no menu e oferece o modal com as ações “Ver depois” e “Ver Notícias”. O último ID visualizado e o contador são mantidos no armazenamento do navegador, sem novas tabelas ou colunas.

A navegação tem duas apresentações responsivas que compartilham a mesma identidade visual. Em telas desktop (a partir de 1180 px), o cabeçalho usa uma área mais larga e distribui horizontalmente os links, com logomarca, ícones, rótulos e controles da conta. Em telas menores (até 1179 px), o cabeçalho fica compacto e o mesmo conjunto de links abre em um drawer lateral à esquerda, com fundo sobreposto. O painel fecha pelo botão de fechar, ao tocar no fundo, ao pressionar Escape ou ao escolher um link. Não há uma segunda cópia dos menus: o mesmo fragmento Thymeleaf controla os dois formatos, preservando os menus por perfil. Os conteúdos das páginas continuam usando os mesmos templates e regras; CSS responsivo organiza as colunas, margens e cartões conforme a largura. Esta é a primeira iteração da adaptação desktop/mobile, não uma duplicação completa de cada tela.

A interface recuperou a régua mensal com separadores semanais, marcadores preenchidos/contornados, bandeiras de follow, reações no catálogo e na agenda, painel de atividade, tema claro/escuro, prévias de anexos e modais de confirmação/justificativa. A agenda usa semanas de segunda-feira a domingo; quando o mês começa no meio da semana, a primeira e a última faixas são parciais. A régua exibe também a abreviação do dia da semana. Os formulários continuam sendo processados pelo Spring MVC, portanto a maioria das operações atualiza a página depois da resposta do servidor, ao contrário da SPA antiga, que atualizava o DOM sem navegação completa.
O tema inicial agora acompanha `prefers-color-scheme` do sistema operacional. Uma escolha manual do usuário fica limitada à sessão da aba. O tema claro tem uma paleta própria de verdes e cinzas claros. Os mesmos sete desenhos de ícones são usados nos dois temas, com arquivos próprios de alto contraste: no tema claro os símbolos azul-marinho e verde-lima aparecem em cartões brancos; no tema escuro os símbolos claros e os detalhes verde-lima aparecem sobre cartões azul-marinho. A imagem padrão usa o PNG transparente `player-default-v2.png`, permitindo que o fundo de cada tema apareça através das áreas transparentes. O catálogo oferece filtro por gênero e busca pelo nome do jogo; Notícias oferece filtro por autor (Desenvolvedor, Player ou todos) e busca pelo título da publicação, jogo ou autor. A tela de Notícias é uma listagem; cada item abre `/noticias/{id}`, uma página dedicada que apresenta o texto, anexos e discussão. A página de detalhes do jogo também apresenta suas publicações em lista, com filtro por Todos, Desenvolvedores ou Players; cada item abre `/jogos/{jogoId}/publicacoes/{publicacaoId}`, reutilizando a mesma página dedicada de discussão. Nessa rota, o retorno volta para a aba de publicações do jogo e mantém o filtro selecionado. Os comentários podem ser curtidos/descurtidos, editados e excluídos pelo próprio autor. O autor da publicação pode editar seu conteúdo. Players precisam seguir o jogo para comentar. O detalhe do jogo apresenta o responsável logo abaixo do nome do jogo e antes da descrição. Os filtros são aplicados no servidor sobre os resultados permitidos ao usuário e não alteram a estrutura do banco.

### Proteção das páginas e sessão

`PageSessionService` resolve o usuário pela sessão HTTP existente (`jogaquandoToken`) e pelo `SessionStore`. `PageAuthenticationConfig` registra um `HandlerInterceptor` para os controllers de páginas Thymeleaf do pacote `com.agendagamer.api.web`. Antes de renderizar uma página ou executar uma ação de formulário, o interceptor verifica se o token da sessão ainda corresponde a um usuário ativo no `SessionStore`. Se não houver sessão válida, a resposta redireciona para `/login`.

As rotas públicas de autenticação são `/`, `/login`, `/cadastro`, `/verificar-email` e `/recuperar-senha`. A página `/chave-recuperacao` exige login, pois é exibida após a autenticação inicial. Arquivos estáticos (`/assets`, `/css`, `/js`, `/webjars` e `/uploads`) não passam pela validação de página. Os controllers REST do pacote `com.agendagamer.api.controller` continuam usando seu próprio mecanismo de autenticação por token. Essa proteção não cria atributos, tabelas ou colunas no PostgreSQL.

#### Conta autenticada com e-mail pendente: modo de consulta

Uma conta cujo e-mail ainda não foi confirmado pode entrar na plataforma e navegar pelas páginas permitidas ao seu perfil. Ela pode consultar a agenda, o catálogo, os detalhes dos jogos, a lista de publicações e a discussão já existente, além de visualizar perfis e suas próprias páginas. A confirmação não é exigida para leitura.

Enquanto `emailVerificado` estiver falso, as operações sociais de escrita ficam bloqueadas: seguir ou deixar de seguir jogos, curtir ou descurtir jogos e comentários, criar comentários, editar/excluir comentários próprios, criar publicações e editar/excluir publicações próprias. O bloqueio definitivo é executado no `GameService`, que consulta o valor atual de `emailVerificado` no `UserRepository`; portanto, não depende de JavaScript nem de os botões estarem desabilitados no navegador. A interface também desabilita os controles correspondentes e orienta o usuário a confirmar o e-mail em Meu perfil.

A criação e a administração de jogos de um Responsável não são bloqueadas por essa regra, pois a restrição solicitada é específica das interações sociais listadas acima. Alterar senha, foto, preferências e corrigir/confirmar o endereço continuam sendo operações da própria conta.

### PostgreSQL

É o banco de dados relacional utilizado pelo sistema. No ambiente hospedado, ele é fornecido pelo Supabase; o Supabase SQL Editor permite executar SQL e consultar as tabelas. Para desenvolvimento local, também pode ser usado um servidor PostgreSQL instalado na máquina.

O modelo mantém as nove tabelas originais (`Player`, `Administrador`, `ResponsavelJogo`, `Jogo`, `Publicacao`, `Comentario`, `SegueJogo`, `CurtidaJogo` e `CurtidaComentario`) e acrescenta somente `Denuncia`, conforme o modelo aprovado para reports. Nenhuma coluna foi adicionada às tabelas originais.

O tipo MySQL `SET` utilizado anteriormente em `Jogo.genero` foi convertido para `VARCHAR(255)` no PostgreSQL. O Java valida os gêneros permitidos e armazena os valores selecionados separados por vírgulas, sem criar uma coluna adicional.

### Jasypt

É a biblioteca de criptografia utilizada pelo projeto. A versão local mantém Jasypt 1.9.3 e os beans de configuração existentes. Nenhuma outra biblioteca de criptografia foi adicionada nesta reorganização.

## 3. Organização das pastas

O PDF acadêmico `Documentacao-AgendaGamer.pdf` é mantido fora deste repositório GitHub, conforme solicitado. Ele não é necessário para compilar ou executar a aplicação.

```text
JogaQuando/
├── README.md
├── README-ARQUITETURA.md
├── AUDITORIA-FUNCIONAL-DA-MIGRACAO.md
├── database/GSJOGOS-POSTGRESQL-UNICO.sql
├── EMAILJS-CONFIGURACAO.md
└── backend/
    ├── pom.xml
    ├── lib/
    │   └── jasypt-1.9.3.jar
    └── src/main/
        ├── java/com/agendagamer/api/
        │   ├── controller/       # Endpoints da API que já existiam
        │   ├── web/              # Controllers de páginas Thymeleaf
        │   ├── service/           # Regras e serviços (inclui ReportService)
        │   ├── repository/        # Consultas SQL e persistência (inclui ReportRepository)
        │   ├── dto/               # Objetos usados para receber dados
        │   ├── security/          # Criptografia e validações
        │   └── config/            # Configurações do Spring
        └── resources/
            ├── templates/
            │   ├── fragments/     # Cabeçalho e mensagens reaproveitáveis
            │   ├── auth/          # Login, cadastro e recuperação
            │   ├── player/        # Agenda, catálogo, follows, notícias, perfil
            │   ├── responsavel/   # Meus jogos e formulário de jogo
            │   └── admin/         # Moderação e edição administrativa
            └── static/
                ├── assets/        # Ícones e imagens padrão
                └── css/           # Estilos do site
```

A agenda monta a régua com todos os dias do mês atual e cria uma seção para cada semana de segunda-feira a domingo, mesmo quando não há jogos. Sem lançamentos, a seção informa “Não há lançamentos nesta semana”. O endpoint autenticado `/agenda/estado` devolve uma assinatura dos jogos e datas do mês atual. O JavaScript consulta esse endpoint periodicamente; quando percebe inclusão, remoção ou alteração de dados relevantes de um lançamento, recarrega a agenda para redistribuir o jogo na semana correta. A virada de dia/mês continua sendo verificada no fuso `America/Sao_Paulo`.

## 4. Como uma página funciona?

Exemplo: abrir a agenda.

1. O navegador solicita `GET /agenda`.
2. `AgendaPageController.agenda()` recebe a requisição.
3. O controller identifica a sessão e o mês solicitado.
4. `GameService` aplica as regras de agenda e idade.
5. `GameRepository` consulta os jogos no PostgreSQL.
6. `PageViewSupport` prepara dados de apresentação, como data, imagem padrão e gêneros legíveis.
7. O controller adiciona os dados ao `Model` e retorna `player/agenda`.
8. Thymeleaf preenche `templates/player/agenda.html`.
9. O navegador recebe o HTML e aplica Bootstrap + `site.css`.

## 5. O que é Controller, Service e Repository?

**Controller:** é a entrada da operação. Recebe o pedido do navegador, coleta os campos do formulário e escolhe qual serviço chamar. Deve ser simples e não concentrar regras de negócio.

**Service:** contém a lógica da funcionalidade. Por exemplo, `GameService` verifica se um Player pode comentar, se segue o jogo e se o conteúdo respeita os limites.

**Repository:** contém as consultas SQL. Por exemplo, `GameRepository` busca jogos, follows, publicações e comentários.

A página Thymeleaf é a camada de apresentação. Não deve decidir se uma operação é permitida. Mesmo que um botão não apareça, o Java precisa conferir a permissão quando o formulário chega.

## 6. Páginas e rotas principais

| Área | Rota | Template |
|---|---|---|
| Login | `/login` | `auth/login.html` |
| Cadastro | `/cadastro` | `auth/cadastro.html` |
| Verificação | `/verificar-email` | `auth/verificar-email.html` |
| Recuperação | `/recuperar-senha` | `auth/recuperar-senha.html` |
| Agenda | `/agenda` | `player/agenda.html` |
| Estado dos lançamentos da agenda (JSON autenticado) | `/agenda/estado` | `AgendaPageController.agendaState()` |
| Catálogo | `/jogos` | `player/jogos.html` |
| Detalhe do jogo | `/jogos/{id}` | `player/jogo-detalhe.html` |
| Follows | `/meus-follows` | `player/follows.html` |
| Listagem de publicações | `/noticias` | `player/noticias.html` |
| Publicação individual e discussão pela área Notícias | `/noticias/{id}` | `player/publicacao-detalhe.html` |
| Publicação individual e discussão pela página do jogo | `/jogos/{jogoId}/publicacoes/{publicacaoId}` | `player/publicacao-detalhe.html` |
| Perfil | `/perfil` | `player/perfil.html` |
| Verificação do novo e-mail (atalho compatível que redireciona para a seção de perfil) | `/perfil/verificar-email` | `redirect:/perfil#confirmar-email` |
| Alteração de senha (POST) | `/perfil/senha` | `ProfilePageController.changePassword()` |
| Publicações próprias | `/minhas-publicacoes` | `player/minhas-publicacoes.html` |
| Meus jogos | `/responsavel/meus-jogos` | `responsavel/meus-jogos.html` |
| Cadastro/edição de jogo | `/responsavel/jogos/novo` e `/responsavel/jogos/{id}/editar` | `responsavel/jogo-formulario.html` |
| Moderação e denúncias | `/administrador/moderacao?tipo=denuncias` | `admin/moderacao.html` |
| Enviar denúncia (POST) | `/denuncias` | `ReportPageController.create()` |
| Analisar denúncia (POST) | `/administrador/denuncias/{id}/decidir` | `ReportPageController.decide()` |

## 7. Banco de dados e preservação

O projeto contém um único script SQL completo de instalação e demonstração: `database/GSJOGOS-POSTGRESQL-UNICO.sql`. Ele inicia uma transação, remove e recria somente as tabelas do JogaQuando e carrega registros fictícios. O PostgreSQL gerenciado pelo Supabase não permite executar `DROP DATABASE` pelo SQL Editor conectado à própria base; por isso o script não apaga o banco inteiro. Mesmo assim, ele é destrutivo para as tabelas do sistema. Não execute no Supabase atual se quiser preservar os dados existentes. Os índices de denúncia e os dados de demonstração estão incorporados ao mesmo arquivo.

`database/GSJOGOS-POSTGRESQL-UNICO.sql` contém o DDL das nove tabelas originais e da tabela `Denuncia`, incluindo os índices `idx_denuncia_player_estado` e `idx_denuncia_responsavel_estado`. O mesmo arquivo também contém os INSERTs fictícios de demonstração. Não existem mais scripts SQL auxiliares separados. A tabela `Denuncia` já deve existir no Supabase antes de publicar o backend; este script também a cria quando usado em uma instalação de demonstração nova. A inicialização do Spring não executa SQL automaticamente (`spring.sql.init.mode=never`).

A tabela `Denuncia` é a única tabela adicionada nesta funcionalidade, de acordo com o modelo aprovado. Não foi criada uma tabela de histórico permanente; as denúncias também são temporárias e desaparecem quando o alvo/autor chega ao hard delete de dois meses.

A migração automática que regravava os dados pessoais existentes na inicialização foi removida desta cópia local para preservar os registros atuais. O serviço Jasypt continua descriptografando dados que já estejam no formato protegido e também consegue ler os valores antigos que ainda estejam em texto simples. Novos cadastros e alterações solicitadas pelo usuário continuam criptografando os campos pessoais. O login não altera automaticamente a representação criptográfica da senha existente. As consultas de catálogo, agenda, jogos e comentários também não reescrevem os contadores das tabelas durante a leitura; contadores são atualizados quando o usuário registra uma reação.

## 8. Denúncias e análise administrativa

`ReportPageController` recebe o formulário de denúncia e o POST de decisão administrativa. `ReportService` contém as regras, e `ReportRepository` executa as consultas à tabela `Denuncia`. A identidade do denunciante é sempre obtida da sessão; o formulário nunca envia o ID do próprio denunciante.

Os tipos de alvo aceitos são Player, Responsável, Jogo, Publicação e Comentário. A tabela usa `idPlayer`/`idResponsavelJogo` para o denunciante e `idPlayerDenunciado`/`idResponsavelDenunciado` para o usuário denunciado. O serviço valida que exista exatamente um denunciante e um alvo, valida o registro ativo, impede autodenúncia, exige e-mail confirmado, impede uma segunda denúncia do mesmo alvo pelo mesmo denunciante e limita a três denúncias pendentes por conta. O serviço bloqueia a linha da conta (`SELECT ... FOR UPDATE`) dentro da transação antes de contar e inserir, reduzindo o risco de duas requisições simultâneas ultrapassarem o limite.

A tela de Moderação acrescenta a aba Denúncias. O Administrador visualiza o denunciante, o tipo de alvo, dados do usuário/conteúdo denunciado, jogo associado, autor, texto e anexo quando existirem. Uma aprovação aplica a rotina de moderação já existente: usuários são desativados; jogos, publicações e comentários recebem estado desativado, justificativa e data de exclusão para dois meses. Publicação aprovada também desativa seus comentários. Uma recusa apenas encerra a denúncia sem alterar o alvo.

As FKs para conteúdo/contas denunciadas usam `ON DELETE SET NULL`, conforme o DDL escolhido. Para respeitar a política de hard delete total após dois meses, `ExpiredDataCleanupService` remove primeiro as denúncias ligadas aos alvos cuja retenção venceu; depois elimina o conteúdo/conta. As FKs dos denunciantes e do administrador analisador usam `ON DELETE CASCADE`, portanto denúncias associadas a uma conta excluída também desaparecem. Não são guardados snapshots, cópias do texto ou histórico permanente após o prazo.

## 9. Redução de JavaScript

Na versão anterior, o arquivo único `index.html` tinha 108.358 bytes de JavaScript, 146 declarações de funções e 16 funções atribuídas a variáveis. A versão Thymeleaf mantém dois arquivos externos compactos para interações de interface; não há JavaScript inline nas páginas nem atributos `onclick`/`onchange`. O JavaScript do Bootstrap continua desativado.

O inicializador do tema acompanha a preferência do sistema operacional antes da primeira pintura. O arquivo `site.js` controla o menu recolhível, alternância manual do tema, switches de preferências, máscaras e validações imediatas dos formulários, prévias de arquivos, diálogos e consulta de notificações. Essas verificações no navegador servem para dar retorno rápido; as regras definitivas continuam no Spring MVC. O catálogo, agenda, perfil, follows e operações de escrita são renderizados e processados pelo servidor.

A consequência é que operações como curtir, seguir, comentar, editar e salvar passam a solicitar uma nova resposta do servidor e, normalmente, recarregam a página. As animações e transições visuais continuam sob responsabilidade do CSS.

## 10. Limitações funcionais desta reorganização

A área de Notícias apresenta uma listagem filtrável. A página de cada jogo também apresenta uma listagem filtrável das publicações daquele jogo. Em ambas, cada item abre uma página própria com anexos, comentários, reações e ações de edição/exclusão para os autores correspondentes. Players podem participar das discussões quando seguem o jogo; Responsáveis podem abrir e editar suas próprias publicações em **Minhas publicações**. Na página do jogo, o retorno da discussão preserva o jogo e o filtro de autor selecionado. O foco desta etapa foi reorganizar a arquitetura e manter as operações sobre as tabelas existentes. A equivalência visual não é pixel a pixel: formulários server-side causam recarregamento de página, enquanto a SPA antiga atualizava partes do DOM. O envio transacional de verificação e recuperação está integrado ao EmailJS por API REST no backend; as notificações gerais de novas publicações por e-mail continuam fora do escopo.


## Atualização visual e agenda com múltiplos lançamentos por dia

### Cartões de publicação no detalhe do jogo

A lista de publicações da página do jogo reutiliza a estrutura visual `publication-card` da página Notícias. O cartão inteiro é um link para `/jogos/{jogoId}/publicacoes/{publicacaoId}`, mantendo o filtro de autor selecionado. O cartão apresenta avatar, autor, tipo de perfil, jogo, gêneros, título, resumo e total de comentários. A consulta de `GameRepository.publications` obtém esses dados e conta os comentários ativos por publicação; nenhuma tabela ou coluna adicional é necessária.

### Régua mensal com vários jogos na mesma data

`AgendaPageController` monta uma lista de `AgendaGameMarker` para cada dia, em vez de selecionar apenas o primeiro jogo encontrado. Cada marcador possui ID, nome, imagem, gêneros, preço e estado de follow. O template renderiza uma miniatura independente por jogo. Ao passar o mouse ou focar com teclado, `site.js` posiciona uma prévia fora da área de rolagem horizontal da régua; clicar conduz ao cartão daquele lançamento. Assim, dois ou mais jogos na mesma data nunca compartilham ou ocultam um único marcador.

### Ícones e avatar padrão

Os ícones claros mantêm a arte navy/verde-lima em cartões brancos. Os novos arquivos `*-dark.png` reutilizam a mesma geometria e os mesmos símbolos, mas invertem o contraste para símbolos claros e detalhes verde-lima sobre cartões azul-marinho. O layout escolhe os arquivos conforme o tema. O novo fallback de usuário é `player-default-v2.png`, um PNG com canal alfa e fundo transparente. A função `PageViewSupport.image` também reconhece aliases de placeholders antigos como fallback em tempo de leitura; não grava nem altera dados pessoais no PostgreSQL.


## Perfil, senha, publicações e confirmação de e-mail

A página Meu perfil permite alterar a senha mediante confirmação da senha atual. A nova senha é validada no Java com as mesmas regras de segurança aplicadas no cadastro (mínimo de oito caracteres, letra maiúscula e caractere especial), exige confirmação e é armazenada pelo serviço Jasypt já utilizado pelo projeto.

O autor de uma publicação pode excluí-la pela página individual. A operação verifica a autoria no repositório e marca a publicação e seus comentários como desativados, preenchendo `dataExclusao` com o prazo de dois meses; não executa exclusão física imediata. A exclusão está disponível para Players e Responsáveis sobre suas próprias publicações. A permissão de exclusão de publicações pelo Responsável já estava prevista no RF36 do documento funcional; a interface passou a expor essa operação, e o Player também pode remover sua própria publicação.

A situação do e-mail verificado ou pendente é exibida somente dentro de Meu perfil, na seção “Verificação de e-mail”; não existe item de verificação no menu de navegação nem indicador junto ao nome no cabeçalho. Quando o usuário altera o e-mail, o sistema verifica unicidade, grava o novo valor criptografado, define `emailVerificado=FALSE` e gera um token de verificação de 24 horas nos campos existentes `token`, `tokenTipo` e `tokenValidade`. A própria página Meu perfil apresenta o campo para digitar o código recebido por e-mail e permite solicitar outro envio. O token permanece no servidor e não é exibido no HTML nem devolvido nas respostas públicas de cadastro ou de alteração do e-mail. Enquanto a confirmação estiver pendente, o usuário continua podendo navegar e consultar as áreas permitidas ao seu perfil. As operações sociais de escrita (seguir, curtir/descurtir, comentar e criar/editar/excluir publicações ou comentários) são bloqueadas no `GameService` e também ficam desabilitadas na interface. O acesso não é redirecionado obrigatoriamente ao perfil; o link de confirmação é apresentado como orientação. A página pública `/verificar-email` permanece disponível para a confirmação inicial do cadastro. Nenhuma tabela ou coluna foi adicionada.

O envio transacional pelo EmailJS é opcional e controlado por `EMAILJS_ENABLED`. Quando habilitado e configurado, o backend envia códigos de verificação e a chave de recuperação. Quando o envio de confirmação falha no cadastro, o cadastro permanece criado e a pessoa é redirecionada ao login com a orientação para solicitar novo envio em Meu perfil. O código nunca é exibido localmente. A chave de recuperação continua disponível na etapa de primeiro login confirmada, conforme o fluxo próprio dessa funcionalidade. A configuração das credenciais, IDs e templates está em `EMAILJS-CONFIGURACAO.md`.

O avatar padrão utiliza `player-default-v2.png`, PNG transparente fornecido para o projeto. O fundo do contêiner também fica transparente para que a mesma imagem funcione sobre as superfícies dos temas claro e escuro.


### Tamanho dos marcadores na régua

As miniaturas individuais de cada lançamento foram aumentadas para facilitar o reconhecimento das capas. Quando vários jogos compartilham a mesma data, as miniaturas quebram em linhas dentro do dia, sem se sobrepor; a altura da linha da régua acompanha a quantidade de marcadores. A prévia de cada jogo continua disponível por mouse e foco de teclado.



## 11. Layout responsivo desktop e mobile — primeira iteração

A primeira adaptação foi implementada mantendo uma única identidade visual e a mesma árvore de navegação. Não existem controllers, permissões, dados ou regras duplicadas para cada dispositivo.

### Desktop — a partir de 1180 px

- Cabeçalho horizontal mais largo, com área útil de até 1800 px.
- Logomarca à esquerda, links de navegação distribuídos pela faixa central e avatar/tema/sair à direita.
- Os links mantêm ícones e rótulos, com o indicador visual verde-lima da página ativa.
- O conteúdo principal ganha uma largura máxima maior para aproveitar monitores largos, sem deixar linhas de leitura excessivas.

### Mobile e tablet — até 1179 px

- Cabeçalho compacto com logomarca, botão Menu e controles da conta.
- O botão Menu abre um drawer lateral à esquerda, ocupando até 86% da largura (com limite de 350 px).
- O drawer mantém os mesmos ícones, rótulos, ordem e links disponíveis para aquele perfil no desktop.
- Um fundo escurecido cobre a página enquanto o painel está aberto. O usuário pode fechar pelo botão X, tocando fora do painel, pressionando Escape ou selecionando um destino.
- A navegação tem foco de teclado, rótulos acessíveis e bloqueia a rolagem do conteúdo de fundo enquanto o drawer está aberto.
- Em telas estreitas, o cabeçalho reduz logomarca, avatar e espaçamentos sem alterar as cores ou os desenhos da marca.

### Identidade visual compartilhada

Os dois layouts usam a mesma logomarca, paleta navy/verde-lima, tipografia, cartões, ícones por tema e linguagem visual. A diferença é de distribuição e navegação: não há barra inferior no mobile e não há uma versão separada da aplicação. Os mesmos templates Thymeleaf são ajustados por CSS e pelo pequeno controlador de menu em `static/js/site.js`.

### Próximos testes visuais

1. Agenda em 1440 px, 1280 px, 1024 px, 768 px e 390 px, incluindo o drawer aberto e fechado.
2. Conferir que os menus de Player, Responsável e Administrador não cortam nomes ou ícones.
3. Conferir régua com muitos lançamentos, semanas vazias, publicação individual, perfil e formulários em telas pequenas.
4. Verificar navegação por teclado, Escape e clique no fundo do drawer.
5. Ajustar cartões e colunas individualmente somente depois de validar a primeira iteração no navegador.

As regras de negócio, permissões, filtros, datas, notificações, validações e schema PostgreSQL são compartilhados pelos formatos. A mudança de layout não exige novas tabelas ou colunas.


### Refinamento da agenda em telas pequenas

Em larguras até 700 px, os cards de lançamento usam três áreas alinhadas: data, miniatura compacta da capa e informações do jogo. Isso evita que o bloco de informações caia para uma coluna estreita abaixo da capa. Em telas até 380 px, as dimensões são reduzidas novamente para preservar a leitura sem esconder preço, gênero, data ou ação de follow.

Na régua mensal, os marcadores usam miniaturas de 30 × 40 px e ficam empilhados dentro de cada dia em qualquer tamanho de tela. Assim, três ou mais jogos na mesma data permanecem individualmente visíveis, com a prévia existente por mouse e foco de teclado. O menu mobile continua sendo um drawer lateral deslizante, agora com largura e cabeçalho ajustados para telas menores; a identidade visual, os ícones e os destinos são os mesmos do desktop.


## Envio transacional de e-mails com EmailJS

`EmailJsService` utiliza o `HttpClient` nativo do Java 26 para chamar `POST https://api.emailjs.com/api/v1.0/email/send`. Não foi adicionada biblioteca de SMTP ou dependência extra ao Maven. A Private Key é enviada somente pelo backend no parâmetro `accessToken`; não aparece em templates, HTML, JavaScript ou respostas da aplicação. A API também recebe a Public Key em `user_id`.

O serviço aceita um Service ID e um Template ID para verificação e outro par para recuperação. Isso permite usar os dois serviços que foram criados no painel EmailJS; se ambos os templates usam o mesmo serviço, basta informar o mesmo Service ID nas duas variáveis. Os parâmetros esperados são `to_email`, `to_name`, `codigo_verificacao` e `validade_codigo` no template de verificação; `to_email`, `to_name` e `chave_recuperacao` no template de recuperação.

O envio de verificação acontece após o cadastro, quando o endereço é alterado em Meu perfil e quando o usuário solicita um novo código. A API REST também envia a confirmação quando o e-mail é alterado em `/api/perfil` e permite solicitar outro envio em `POST /api/perfil/verificar-email/reenviar`; as respostas públicas informam apenas o resultado do envio, nunca o token. A chave de recuperação já existente é enviada na primeira exibição da página de chave após o primeiro login com e-mail confirmado. O Java continua sendo responsável por gerar, armazenar, validar e expirar os códigos e a chave; o EmailJS somente transporta as mensagens. A validade de verificação permanece em 24 horas, conforme `tokenValidade` no banco atual.

O envio é tolerante a falhas: indisponibilidade, ausência de configuração ou resposta não-2xx não desfaz o cadastro nem a alteração do e-mail. Nesses casos, a interface informa a falha e oferece o reenvio pelo perfil, sem expor o código. A chave de recuperação permanece visível na página de primeira exibição, pois é uma credencial de recuperação que o próprio usuário precisa guardar nesse fluxo. Os logs registram apenas o tipo de operação e o status HTTP, nunca o payload, e-mail, token ou chave. Os envios são serializados para respeitar o limite documentado de uma chamada por segundo. Um HTTP 2xx indica que a solicitação foi aceita pelo EmailJS, não que o destinatário já abriu ou recebeu a mensagem.

A configuração completa está em `EMAILJS-CONFIGURACAO.md`; as variáveis são definidas na configuração de execução da IntelliJ ou no ambiente do servidor. `.env.example` contém somente nomes e valores vazios; o Spring Boot não carrega `.env` automaticamente. Nenhuma tabela ou coluna foi adicionada para o envio de e-mail. A preferência de notificações por e-mail continua sem integração com avisos gerais de novas publicações.


## Publicação no Render e Supabase

O repositório usa `render.yaml` na raiz e `backend/Dockerfile` para construir a aplicação com JDK 26 e Maven. No Render, conecte o repositório como Blueprint e configure as variáveis listadas em `.env.example`. Em produção, `STORAGE_PROVIDER=supabase` mantém imagens e anexos no bucket `jogaquando-media`; a chave `SUPABASE_SERVICE_ROLE_KEY` permanece somente no servidor.

O PDF `Documentacao-AgendaGamer.pdf` foi mantido fora do repositório GitHub, conforme solicitado. Guarde o documento separadamente; ele não é necessário para compilar ou executar o sistema.
