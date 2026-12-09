# Configuração do EmailJS no JogaQuando

A integração usa a API REST do EmailJS diretamente pelo backend Java 26 (`java.net.http.HttpClient`). Não foi adicionada uma dependência de e-mail ou SMTP ao Maven. O navegador nunca recebe a Private Key.

## 1. O que é enviado

- **Verificação:** após cadastro de Player ou Responsável; também após alteração ou reenvio do e-mail em Meu perfil.
- **Chave de recuperação:** na primeira exibição da página de chave após o primeiro login de uma conta com e-mail confirmado. Se a conta ainda estiver pendente, o usuário é encaminhado para confirmar o endereço no perfil; a chave só é enviada depois da confirmação. O envio é tentado uma vez por sessão enquanto a página estiver sendo exibida; depois que a pessoa confirma que guardou a chave, o fluxo de primeira exibição termina.
- A redefinição de senha continua usando a chave de recuperação que já existe. O EmailJS não valida nem armazena tokens de autenticação do JogaQuando.

Se o EmailJS estiver desligado ou a chamada falhar, o cadastro não é desfeito. A aplicação informa que o envio não foi concluído e não exibe o código em nenhuma página nem o devolve na resposta pública da API de cadastro. Depois de entrar na conta, a pessoa pode solicitar novo envio em Meu perfil > Verificação de e-mail. A chave de recuperação segue o fluxo separado de primeira exibição após a confirmação do e-mail.

## 2. IDs e chaves

No EmailJS, localize:

- `Public Key` e `Private Key`: **Account → API Keys**.
- `Service ID`: **Email Services**. Como o projeto aceita um serviço diferente por tipo de mensagem, informe o ID do serviço conectado ao modelo de verificação e o ID conectado ao modelo de recuperação. Se ambos usarem o mesmo serviço, repita o mesmo ID nas duas variáveis.
- `Template ID`: abra cada template em **Email Templates** e copie o ID mostrado nas configurações do modelo.

A API REST utilizada é `POST https://api.emailjs.com/api/v1.0/email/send`, com `service_id`, `template_id`, `user_id` (Public Key), `accessToken` (Private Key) e `template_params`. O EmailJS documenta limite de uma requisição por segundo; o serviço Java serializa os envios e respeita esse intervalo.

## 3. Variáveis de ambiente

Configure localmente na IntelliJ em **Run → Edit Configurations → AgendaGamerApplication → Environment variables** ou no Render em **Environment**. Não escreva valores reais no código, em `application.yml`, em templates ou no GitHub.

```text
EMAILJS_ENABLED=true
EMAILJS_API_URL=https://api.emailjs.com/api/v1.0/email/send
EMAILJS_PUBLIC_KEY=SUA_PUBLIC_KEY
EMAILJS_PRIVATE_KEY=SUA_PRIVATE_KEY
EMAILJS_VERIFICATION_SERVICE_ID=service_do_template_verificacao
EMAILJS_VERIFICATION_TEMPLATE_ID=template_de_verificacao
EMAILJS_RECOVERY_SERVICE_ID=service_do_template_recuperacao
EMAILJS_RECOVERY_TEMPLATE_ID=template_de_recuperacao
```

O arquivo `.env.example` contém somente nomes de variáveis e campos vazios. O Spring Boot desta aplicação não carrega `.env` automaticamente; use as variáveis de ambiente da configuração de execução da IDE ou do sistema operacional.

Para desligar temporariamente o envio sem remover as credenciais, defina `EMAILJS_ENABLED=false`. No Render, cadastre os IDs e as chaves em Environment; não os grave no repositório.

## 4. Variáveis que os templates devem conter

**Template de verificação**

- Campo **To Email**: `{{to_email}}`.
- Campo **To Name** (se utilizado): `{{to_name}}`.
- `{{codigo_verificacao}}` — código gerado pelo Java.
- `{{validade_codigo}}` — texto `24 horas` (a validade configurada no banco atual).

**Template de chave de recuperação**

- Campo **To Email**: `{{to_email}}`.
- Campo **To Name** (se utilizado): `{{to_name}}`.
- `{{chave_recuperacao}}` — chave de recuperação já existente na conta.

Os nomes das variáveis precisam corresponder exatamente. O assunto e o HTML podem ser personalizados no painel sem mudar o Java.

## 5. Privacidade e segurança

- Mantenha a Private Key apenas no backend e em variáveis de ambiente.
- Não a coloque no JavaScript, HTML, repositório ou arquivo enviado a terceiros.
- Desative **Save Activity / Save History** (ou a opção equivalente de armazenamento de atividade) nos dois templates, para reduzir retenção dos códigos e chaves nos registros do provedor. A política de privacidade do EmailJS informa que a atividade de requisições pode ser desativada nas configurações do template.
- Não ative **Save Contacts** nos templates de autenticação.
- Não registre tokens, chaves, conteúdo do payload ou endereços completos nos logs da aplicação.
- Um HTTP 2xx confirma que o EmailJS aceitou a solicitação; não garante que a mensagem chegou à caixa de entrada. Confira spam e o histórico de eventos do provedor.

## 6. Limites e comportamento

- A aplicação não desfaz o cadastro quando o provedor está indisponível. Nesse caso, informa que a conta foi criada e redireciona ao login; a conta pendente pode entrar e solicitar novo envio em Meu perfil > Verificação de e-mail.
- Em falha de envio no cadastro ou na alteração de e-mail, o código não é exibido localmente nem devolvido nas respostas públicas da API. No perfil, a pessoa pode solicitar novo envio quando o serviço estiver configurado.
- A chave de recuperação continua visível na tela de primeira exibição, para a pessoa poder guardá-la mesmo se o envio falhar.
- O serviço Java não faz tentativas automáticas repetidas, para evitar consumir a cota gratuita ou reenviar segredos involuntariamente.
- Verifique os limites atuais do plano EmailJS no painel, pois cotas e condições podem mudar.

## 7. Teste recomendado

1. Teste cada template no painel EmailJS.
2. Configure as oito variáveis na IntelliJ ou no Render e reinicie/republique a aplicação.
3. Crie uma conta de teste com um endereço que você controla.
4. Confirme o código recebido.
5. Faça o primeiro login e confira o e-mail com a chave de recuperação.
6. Altere o e-mail em Meu perfil, confira a nova mensagem e confirme o novo endereço.
7. Teste o reenvio de código. Opcionalmente, desligue temporariamente `EMAILJS_ENABLED` e confirme que a aplicação informa a indisponibilidade sem expor o código.

Nenhuma tabela ou coluna adicional é necessária para esta integração.
