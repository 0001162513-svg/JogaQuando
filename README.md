# JogaQuando — Java 26, Thymeleaf, PostgreSQL e Supabase

Sistema acadêmico desenvolvido com Java 26, Spring Boot 4.2.0, Thymeleaf, Bootstrap 5.3.8, HTML, CSS e PostgreSQL. O Spring Boot entrega as páginas HTML renderizadas pelo servidor e também executa as regras de negócio.

## Tecnologias e arquitetura

- **Java 26 + Spring Boot 4.2.0:** backend, controllers, regras de negócio e validações.
- **Thymeleaf:** renderização das páginas no servidor.
- **Bootstrap 5.3.8 + CSS próprio:** estrutura responsiva e identidade visual. O JavaScript foi reduzido aos pequenos comportamentos da interface; o Java continua responsável pela segurança e pelas regras.
- **PostgreSQL no Supabase:** banco de dados.
- **Supabase Storage:** armazenamento de capas, avatares e anexos.
- **EmailJS:** envio transacional de confirmação de e-mail e chave de recuperação, chamado exclusivamente pelo backend Java.
- **Jasypt 1.9.3:** biblioteca de criptografia utilizada conforme as restrições do projeto.

A estrutura geral está no `README-ARQUITETURA.md`. A comparação de funcionalidades está em `AUDITORIA-FUNCIONAL-DA-MIGRACAO.md`. A configuração do provedor de e-mail está em `EMAILJS-CONFIGURACAO.md`.

## Funcionalidades cobertas

- Cadastro e login de Player, Responsável de Jogo e Administrador.
- Confirmação de e-mail e reenvio de código pelo perfil; o código nunca é exibido na página quando o envio falha.
- Recuperação de conta pela chave de recuperação e redefinição de senha.
- Agenda, catálogo, filtros, detalhes de jogos e opção de visualizar todos os jogos.
- Follows, notícias, publicações, comentários, anexos e reações.
- Cadastro, edição e exclusão lógica de jogos pelo Responsável.
- Perfil próprio e público, imagem, preferências e avisos de moderação.
- Moderação de contas, jogos, publicações e comentários, com retenção temporária de dois meses.
- Denúncias de usuários, jogos, publicações e comentários, com análise administrativa.

A preferência de notificações por e-mail continua registrada, mas não representa envio automático de avisos gerais de novas publicações. O EmailJS desta versão é usado para mensagens transacionais de verificação e recuperação.

## Estrutura do repositório

```text
JogaQuando/
├── backend/
│   ├── Dockerfile
│   ├── pom.xml
│   ├── lib/jasypt-1.9.3.jar
│   └── src/
├── database/
│   └── GSJOGOS-POSTGRESQL-UNICO.sql
├── .env.example
├── render.yaml
├── EMAILJS-CONFIGURACAO.md
├── README-ARQUITETURA.md
├── AUDITORIA-FUNCIONAL-DA-MIGRACAO.md
└── README.md
```

O PDF da documentação acadêmica fica fora do GitHub e não é necessário para executar a aplicação.

## Sincronizar esta cópia com o GitHub

A branch `nova-versao-jogaquando` foi criada a partir da `main`. Para enviar esta versão completa à branch no Windows, extraia o ZIP, abra o PowerShell dentro da pasta `JogaQuando` e execute `./ENVIAR-PARA-BRANCH.ps1`. O script clona somente a branch de integração, substitui os arquivos antigos nessa cópia local e pede a confirmação `ENVIAR` antes do commit e push. Ele não faz push para `main` e interrompe se encontrar o PDF ou mais de um arquivo SQL.

## 1. Requisitos para desenvolvimento local

- JDK 26.
- Maven 3.9 ou compatível.
- Projeto PostgreSQL no Supabase ou PostgreSQL local.
- IntelliJ IDEA ou outra IDE compatível com Maven.

## 2. Banco de dados PostgreSQL

O banco de produção/desenvolvimento está no Supabase. O backend utiliza as dez tabelas do sistema, incluindo `Denuncia`, que você já adicionou ao projeto Supabase. Não é necessário executar novamente o DDL de `Denuncia` se a tabela já estiver com as colunas e chaves estrangeiras esperadas.

O arquivo `database/GSJOGOS-POSTGRESQL-UNICO.sql` é um script completo para **instalação/reset de demonstração**. Ele remove e recria somente as tabelas do JogaQuando, cria as dez tabelas, os dois índices de denúncias e insere dados fictícios. O Supabase não permite `DROP DATABASE` pelo SQL Editor conectado ao próprio banco; por isso o script remove as tabelas do projeto, não o banco inteiro. **Não execute esse arquivo no Supabase atual se precisar preservar usuários, jogos ou outros registros existentes.**

O tipo MySQL `SET` de `Jogo.genero` foi convertido para `VARCHAR(255)` no PostgreSQL. O Java valida os gêneros permitidos e grava a lista selecionada separada por vírgulas. Não foi adicionada coluna nova para essa conversão.

## 3. Configurar PostgreSQL no Render

No Supabase, abra **Connect → Session pooler** e copie os dados de conexão. Para Render em ambiente IPv4, utilize o Session Pooler e a porta exibida no painel. Configure no Render:

| Variável | Valor |
|---|---|
| `DB_URL` | `jdbc:postgresql://HOST_DO_POOLER:5432/postgres?sslmode=require` (copie o host real do painel) |
| `DB_USERNAME` | usuário completo exibido pelo Session Pooler |
| `DB_PASSWORD` | senha do banco PostgreSQL |
| `DB_POOL_SIZE` | `5` |

Não invente o host nem monte o hostname manualmente: copie os valores exibidos no Supabase.

## 4. Configurar Supabase Storage

Configure as variáveis:

| Variável | Valor |
|---|---|
| `STORAGE_PROVIDER` | `supabase` |
| `SUPABASE_URL` | Project URL do Supabase |
| `SUPABASE_SERVICE_ROLE_KEY` | chave secreta de servidor do Supabase |
| `SUPABASE_STORAGE_BUCKET` | `jogaquando-media` |

A chave `service_role` deve existir somente nas variáveis de ambiente do Render. Nunca coloque essa chave no HTML, JavaScript, README ou GitHub. O bucket deve aceitar imagens JPG/PNG e vídeos MP4, com limite de tamanho compatível com a aplicação (10 MB por arquivo).

## 5. Configurar Jasypt

O projeto utiliza Jasypt 1.9.3, carregado do JAR local em `backend/lib`. Configure `JASYPT_PASSWORD`, `JASYPT_SALT`, `JASYPT_DATA_PASSWORD` e `JASYPT_DATA_SALT`. Os dados de demonstração existentes dependem dos valores usados quando foram criptografados; não altere senha ou salt sem um plano de recriptografia. Os valores de demonstração estão documentados em `.env.example` e não devem ser tratados como segredos adequados para um ambiente real.

## 6. Configurar EmailJS

Configure `EMAILJS_ENABLED=true`, `EMAILJS_PUBLIC_KEY`, `EMAILJS_PRIVATE_KEY`, `EMAILJS_VERIFICATION_SERVICE_ID`, `EMAILJS_VERIFICATION_TEMPLATE_ID`, `EMAILJS_RECOVERY_SERVICE_ID` e `EMAILJS_RECOVERY_TEMPLATE_ID`. Consulte `EMAILJS-CONFIGURACAO.md` para os nomes exatos dos campos dos templates. A Private Key é enviada pelo backend Java e não é exposta ao navegador.

O campo **To Email** dos dois templates deve utilizar `{{to_email}}`. A configuração do EmailJS deve permitir chamadas de aplicações não-browser.

## 7. Publicar no Render

O repositório contém `render.yaml` e `backend/Dockerfile`. No Render:

1. Escolha **New → Blueprint** e conecte o repositório GitHub.
2. O Render localizará `render.yaml` na raiz e criará o Web Service Docker.
3. Preencha todas as variáveis `sync: false` com os valores do Supabase, Jasypt e EmailJS.
4. Confirme que o serviço está usando a branch que passou pelos testes.
5. Aguarde o build e valide login, cadastro, verificação de e-mail, uploads, denúncias e os fluxos dos três perfis.

O Dockerfile usa Maven com JDK 26 para compilar e JRE 26 para executar. O servidor escuta em `0.0.0.0` e usa a variável `PORT` do Render. A aplicação serve frontend e backend na mesma origem.

## 8. Executar localmente

1. Configure as variáveis de ambiente conforme `.env.example` (o Spring Boot não carrega `.env` automaticamente).
2. Abra a pasta `backend` como projeto Maven com JDK 26.
3. Execute `mvn test` para os testes automatizados.
4. Execute `AgendaGamerApplication`.
5. Acesse `http://localhost:8080/`.

Com `STORAGE_PROVIDER=local`, os arquivos são gravados em `backend/uploads`. Para testar Supabase Storage localmente, configure as variáveis correspondentes.

## 9. Contas fictícias de demonstração

Os dados de demonstração do SQL incluem contas de Player, Responsável e Administrador. As credenciais e o comportamento de criptografia estão descritos no arquivo SQL e nas orientações de Jasypt. Troque as credenciais e os segredos antes de qualquer uso externo.

## 10. Observações importantes

- O banco Supabase existente não deve receber o script completo de reset se você pretende preservar os dados atuais.
- A tabela `Denuncia` foi incluída no esquema PostgreSQL de demonstração e já foi adicionada ao seu Supabase, conforme informado.
- O sistema de arquivos do Render é temporário; em produção, mantenha `STORAGE_PROVIDER=supabase`.
- O SessionStore mantém sessões em memória; reinício ou suspensão do serviço pode exigir novo login.
- O plano gratuito do Render pode suspender o serviço após inatividade.
- O PDF acadêmico é mantido separadamente e não faz parte deste repositório GitHub.
