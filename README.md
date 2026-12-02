# JogaQuando — Render + Supabase

Projeto acadêmico desenvolvido com Java 26, Spring Boot 4.2.0, HTML, CSS, JavaScript e PostgreSQL. O HTML é servido pelo próprio Spring Boot em `backend/src/main/resources/static/index.html`.

## Arquitetura de hospedagem

O projeto usa **Spring Boot 4.2.0**, versão compatível com Java 26 (a documentação oficial informa compatibilidade até Java 27). A linha Spring Boot 3.5.x tinha compatibilidade oficial até Java 25; por isso o framework foi atualizado antes da publicação. O starter MVC usa `spring-boot-starter-webmvc`, a nomenclatura recomendada nas versões atuais do Spring Boot.

- **Render Web Service:** executa o back-end Java e também entrega o front-end.
- **Supabase PostgreSQL:** armazena usuários, jogos, publicações, comentários, follows e reações.
- **Supabase Storage:** armazena fotos de perfil, capas de jogos e anexos JPG/PNG/MP4.
- **Jasypt 1.9.3:** única biblioteca de criptografia do projeto. Nenhuma chave do Supabase Storage é enviada ao navegador.

## Estrutura do repositório

```text
JogaQuando/
├── backend/
│   ├── Dockerfile
│   ├── .dockerignore
│   ├── pom.xml
│   ├── lib/jasypt-1.9.3.jar
│   └── src/main/resources/static/index.html
├── GSJOGOS-POSTGRESQL.sql
├── supabase-storage-bucket.sql
├── Documentacao-AgendaGamer.pdf
├── render.yaml
├── .env.example
└── README.md
```

## 1. Criar o projeto no Supabase

1. Crie um projeto em [Supabase](https://supabase.com/).
2. Abra **SQL Editor**.
3. Execute `GSJOGOS-POSTGRESQL.sql` uma única vez. Ele cria as nove tabelas e insere os usuários e jogos de demonstração.
4. Execute `supabase-storage-bucket.sql` para criar o bucket público `jogaquando-media`.
5. Em **Storage → Settings**, confirme que o limite global de upload é de pelo menos 10 MB. O bucket limita cada arquivo a 10 MB e aceita `image/jpeg`, `image/png` e `video/mp4`.
6. Em **Project Settings → API**, copie a Project URL e a chave `service_role` (chave secreta de servidor). Não coloque essa chave no HTML, no JavaScript ou no GitHub.

O bucket é público para leitura porque o sistema exibe fotos, capas e anexos em páginas públicas. Upload e exclusão são realizados pelo back-end, depois das validações de usuário, autoria, formato e tamanho. Qualquer pessoa que possua a URL pública poderá visualizar esses arquivos; não envie documentos pessoais ao bucket.

> **Atenção ao SQL:** `GSJOGOS-POSTGRESQL.sql` começa removendo as nove tabelas do JogaQuando e recriando-as. Execute-o somente em um projeto Supabase novo ou quando realmente quiser apagar os dados de demonstração e começar de novo. Ele não usa `DROP DATABASE`, pois o banco é gerenciado pelo Supabase.

## 2. Configurar a conexão PostgreSQL

No Supabase, abra **Connect** e escolha **Session pooler**. Copie o host, a porta e o usuário exatamente como aparecem no painel. Use a porta `5432` e SSL.

Configure as variáveis no ambiente do Render:

| Variável | Valor |
|---|---|
| `DB_URL` | `jdbc:postgresql://<HOST-DO-SESSION-POOLER>:5432/postgres?sslmode=require` |
| `DB_USERNAME` | `postgres.<PROJECT_REF>` (copie do painel) |
| `DB_PASSWORD` | Senha do banco PostgreSQL do Supabase |
| `DB_POOL_SIZE` | `5` |

O hostname do Session Pooler contém um identificador do cluster e da região. Não tente montá-lo a partir do nome da região; copie o endereço exato em **Connect → Session pooler**. O Session Pooler é a opção recomendada para ambientes IPv4 como o Render. A conexão direta do banco pode depender de IPv6 ou de um add-on IPv4.

## 3. Configurar o Supabase Storage no Render

Configure:

| Variável | Valor |
|---|---|
| `STORAGE_PROVIDER` | `supabase` |
| `SUPABASE_URL` | Project URL, por exemplo `https://<PROJECT_REF>.supabase.co` |
| `SUPABASE_SERVICE_ROLE_KEY` | Chave `service_role` do servidor |
| `SUPABASE_STORAGE_BUCKET` | `jogaquando-media` |

O serviço Java faz o upload para o Storage e grava no PostgreSQL somente a URL pública do objeto. O navegador recebe apenas essa URL. A chave `service_role` permanece no servidor e não pode ser exposta.

Em execução local, `STORAGE_PROVIDER` pode permanecer como `local`; nesse modo os arquivos ficam na pasta `backend/uploads`. Em produção, use `supabase` porque o sistema de arquivos padrão dos serviços Render é temporário.

## 4. Configurar o Jasypt

O projeto utiliza somente Jasypt 1.9.3, com `StandardPBEStringEncryptor`, algoritmo `PBEWithMD5AndDES` e `StringFixedSaltGenerator`.

Configure no Render:

- `JASYPT_PASSWORD`
- `JASYPT_SALT`
- `JASYPT_DATA_PASSWORD`
- `JASYPT_DATA_SALT`

Os INSERTs de demonstração contêm senhas criptografadas no formato anterior, criado com a senha `5`; para conseguir entrar com as contas demonstrativas após o primeiro deploy, mantenha `JASYPT_PASSWORD=5`. O `JASYPT_SALT` pode permanecer `JQ26Salt`. Para os dados pessoais de demonstração, use `JASYPT_DATA_PASSWORD=5` e `JASYPT_DATA_SALT=JQ26Salt`.

**Não altere essas configurações depois que existirem dados criptografados**, a menos que faça uma recriptografia controlada. A senha `5` e as contas públicas abaixo são somente para demonstração acadêmica; antes de disponibilizar o sistema publicamente, altere as senhas das contas de teste e defina segredos próprios. A configuração de criptografia segue a restrição acadêmica de usar somente Jasypt, mas o algoritmo legado `PBEWithMD5AndDES` não é recomendado para um sistema comercial em produção.

## 5. Publicar no Render

O repositório já contém `render.yaml` e `backend/Dockerfile`.

1. Envie a pasta raiz do projeto para um repositório GitHub.
2. No Render, selecione **New → Blueprint** e conecte esse repositório.
3. O Render encontrará `render.yaml` na raiz e criará o Web Service Docker.
4. Preencha as variáveis marcadas como `sync: false` com os valores do Supabase e do Jasypt.
5. Aguarde o build e abra o endereço `https://<nome-do-servico>.onrender.com`.

Se preferir criar manualmente um Web Service, use Runtime **Docker**, Root Directory `backend` e Dockerfile Path `./Dockerfile`. O Dockerfile compila com JDK 26 e Maven e executa com JRE 26. O Spring Boot escuta em `0.0.0.0` e utiliza automaticamente a variável `PORT` fornecida pelo Render.

## 6. Contas de demonstração

| Perfil | E-mail | Senha |
|---|---|---|
| Player | `player@email.com` | `Player@123` |
| Responsável | `dev@email.com` | `Responsavel@123` |
| Administrador | `admin@email.com` | `Admin@123` |

Os dados pessoais fictícios inseridos pelo SQL são criptografados pelo `DataPrivacyMigrationRunner` na primeira inicialização do back-end. O processo é idempotente: dados já marcados com o prefixo Jasypt não são criptografados novamente.

## 7. Limitações que você precisa conhecer

- **Deploy ainda não executado:** os arquivos de implantação foram preparados, mas o deploy depende de um repositório GitHub, credenciais e projeto Supabase que só você pode configurar. O pacote não contém segredos.

- **Dados locais antigos:** este script cria a estrutura PostgreSQL e as contas/jogos de demonstração. Ele não importa automaticamente registros que estejam em seu banco MySQL local nem arquivos que já estejam em `backend/uploads`. A migração desses dados exige exportar o MySQL e converter os registros e enviar os arquivos existentes ao Storage. Não foi fornecido um dump completo do banco local nesta etapa.
- **Sessões:** `SessionStore` mantém tokens em memória. Se o Render reiniciar ou suspender a instância, os usuários precisarão entrar novamente. Com uma única instância de demonstração isso é aceitável, mas sessões não são compartilhadas entre réplicas.
- **Plano gratuito do Render:** serviços gratuitos suspendem após 15 minutos sem tráfego e podem levar cerca de um minuto para acordar. O sistema de arquivos local é temporário; por isso os uploads de produção são enviados ao Supabase Storage.
- **Supabase:** o banco e os arquivos permanecem no Supabase. O projeto e seus limites seguem as condições do plano escolhido.
- **E-mails reais:** verificação e recuperação por e-mail dependem de um provedor SMTP configurado; as rotas de demonstração já existentes não significam que o envio esteja configurado.
- **CORS:** front-end e API são servidos pela mesma origem (`/` e `/api`), então o endereço de produção não exige um segundo serviço de front-end.

## 8. Execução local com PostgreSQL

1. Instale PostgreSQL localmente ou use um projeto Supabase de desenvolvimento.
2. Execute `GSJOGOS-POSTGRESQL.sql` no banco de desenvolvimento.
3. Configure `DB_URL`, `DB_USERNAME` e `DB_PASSWORD` para esse PostgreSQL.
4. Mantenha `STORAGE_PROVIDER=local` para salvar anexos em `backend/uploads`, ou configure Supabase Storage.
5. Abra `backend` na IntelliJ com JDK 26 e execute `AgendaGamerApplication`.
6. Acesse `http://localhost:8080/`.

Para executar os testes automatizados, use `mvn test` dentro de `backend` com JDK 26.

## 9. Regras e arquitetura preservadas

- Três perfis: Administrador, Player e Responsável de Jogo.
- Regras de idade 14+, 16+ e 18+ verificadas no servidor.
- Autoria de publicações e comentários conferida no Java.
- Moderação e exclusão definitiva após dois meses conforme o projeto.
- Uploads validados pelo Java (10 MB, JPG/PNG/MP4).
- Criptografia exclusivamente com Jasypt; não foi adicionada outra biblioteca de criptografia.
- Nenhuma tabela de histórico de notificações foi acrescentada.
