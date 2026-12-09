# Layout responsivo desktop e mobile — JogaQuando

Este documento registra a primeira iteração implementada da navegação responsiva. A identidade visual é compartilhada: logomarca, paleta navy/verde-lima, tipografia, ícones, cartões e regras de negócio permanecem os mesmos. A diferença está na distribuição da navegação e do espaço disponível.

## Desktop — a partir de 1180 px

- Cabeçalho horizontal amplo, com área útil de até 1800 px.
- Logomarca à esquerda; links por perfil distribuídos na faixa central; avatar, tema e sair à direita.
- Links com ícones e rótulos completos. A página atual mantém o marcador de seleção verde-lima.
- O conteúdo principal pode utilizar até 1420 px, mantendo largura de leitura controlada.

## Mobile e tablet — até 1179 px

- Cabeçalho compacto com logomarca, botão Menu e controles da conta.
- O botão abre um menu lateral à esquerda, com largura máxima de 350 px e até 86% da viewport.
- O drawer usa exatamente os mesmos links e ícones disponíveis para o perfil no desktop. Não existe uma segunda navegação ou uma barra inferior.
- O restante da página recebe um fundo escurecido. Fechamento pelo X, toque fora, tecla Escape ou seleção de um link.
- O foco de teclado é visível; enquanto o drawer está aberto, a rolagem do conteúdo de fundo é bloqueada.
- O cabeçalho e os cartões reduzem dimensões e espaçamentos em telas pequenas, sem trocar a identidade visual.

## O que é compartilhado

Os mesmos templates Thymeleaf, controllers, serviços, dados, permissões, validações e rotas são utilizados em desktop e mobile. CSS responsivo cuida das colunas e dimensões; `static/js/site.js` abre e fecha o drawer. Não há duplicação da lógica de negócio nem necessidade de alteração no banco.

## Próxima validação visual

Testar a Agenda e os demais fluxos em 1440 px, 1280 px, 1024 px, 768 px e 390 px. Conferir o drawer por teclado, toque, clique no fundo e seleção de rota. Depois de validar a navegação, ajustar individualmente a composição da Agenda, catálogo, detalhe do jogo, Notícias, publicação, perfil e moderação.

A agenda continua focada no mês atual, com semanas de segunda-feira a domingo e semanas vazias visíveis. Nenhum ajuste de layout muda filtros, datas, permissões ou estrutura PostgreSQL.
