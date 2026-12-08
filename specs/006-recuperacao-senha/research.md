# Research: Recuperação de senha

Decisões técnicas da feature 006. A numeração continua a das features anteriores
(001: R1–R12; 002: R13–R25; 003: R26–R32; 004: R33–R42; 005: R43–R60). Nenhum item do Technical
Context ficou como *NEEDS CLARIFICATION*. Há uma única decisão que depende do operador: **qual conta
SMTP usar em produção** (R64); o código funciona com qualquer uma.

---

## R61. Formato e guarda do token

**Decision**: o token é gerado com `SecureRandom` com **32 bytes** (256 bits) e codificado em
base64url sem preenchimento (43 caracteres). No banco fica apenas o **SHA-256 em hexadecimal**
(64 caracteres) dele, com índice único; o valor em claro só existe no e-mail e na memória durante a
geração.

**Rationale**: com 256 bits de entropia, adivinhar é inviável e não há necessidade de hash lento
nem de sal (BCrypt serve a senhas de baixa entropia). Guardar só o hash cumpre o FR-009: quem
lê o banco (ou um backup) não consegue montar um link válido. A busca é pelo hash do valor
recebido, então não há comparação de texto em claro a proteger contra *timing*.

**Alternatives considered**:
- Token em claro no banco — vazamento do banco daria controle das contas pendentes. Recusado.
- JWT assinado e sem estado — não permite invalidar, nem garantir uso único, sem uma lista no
  banco de qualquer jeito. Recusado.
- Código curto numérico (6 dígitos) — adivinhável com tentativas; exigiria limite muito mais
  rígido. Recusado.

---

## R62. O token vai no fragmento da URL, não na query

**Decision**: o link do e-mail é `{URL pública}/redefinir-senha#token=<token>`. A tela lê o
fragmento, **apaga-o** do endereço com `history.replaceState` e envia o token apenas no corpo de
`POST` (`/password-reset/check` e `/password-reset/confirm`).

**Rationale**: o fragmento não é enviado em nenhuma requisição HTTP, portanto não aparece nos
logs de acesso do nginx e do Caddy nem no histórico do servidor, e fica fora de qualquer
`Referer` (que o nginx já zera com `no-referrer`). Apagá-lo do endereço reduz a exposição no
histórico e em capturas de tela. Atende ao FR-017 (nada de link em logs) por construção.

**Alternatives considered**:
- `?token=` na query — apareceria nos logs de acesso dos proxies. Recusado.
- Token no caminho (`/redefinir-senha/<token>`) — mesmo problema da query.

---

## R63. O pedido é respondido primeiro; o trabalho acontece depois

**Decision**: `POST /auth/password-reset/request` valida o formato do e-mail, aplica os limites (R65)
e **publica um evento** `PasswordResetRequested(email)`; responde `202 Accepted` sem corpo. Um
`@Async @EventListener` (executor de threads virtuais) faz o resto: procura a conta, invalida os
pedidos anteriores, grava o novo (R66) e envia o e-mail. Com e-mail inexistente, e-mail acima do
limite ou conta de dependente, o tratador simplesmente não faz nada.

**Rationale**: o caminho da requisição é idêntico nos três casos (mesma validação, mesmo
consumo de limite, mesmo evento), então o tempo percebido não distingue conta existente de
inexistente (FR-003, SC-003), sem `sleep` artificial. Também desacopla a resposta do SMTP, que pode
ser lento. Falha no envio vira log sem link e sem e-mail (FR-017); a pessoa pode pedir de novo.

**Alternatives considered**:
- Tudo na requisição, com espera mínima fixa — frágil e prende a requisição ao SMTP.
- Fila persistente (tabela de *outbox*) — garantiria entrega após queda do processo, mas é
  complexidade a mais para um e-mail que a pessoa pode simplesmente pedir de novo (Princípio VIII).

**Consequência aceita**: se o processo cair entre responder e enviar, o e-mail não sai e a pessoa
pede de novo. A tela já avisa que "se houver uma conta" a mensagem chegará, e o limite (3 por hora) deixa
tentar de novo.

---

## R64. Envio de e-mail

**Decision**: dependência nova **`spring-boot-starter-mail`** (versão gerenciada pelo Spring Boot).
Uma interface `PasswordResetMailer` com duas implementações: `SmtpPasswordResetMailer`
(`JavaMailSender`) e `LoggingPasswordResetMailer`, escolhida quando `MAIL_HOST` está vazio (só
escreve um aviso de "e-mail não configurado", sem o link, para o app continuar subindo e a
suíte local não depender de SMTP). Configuração por ambiente: `MAIL_HOST`, `MAIL_PORT` (padrão 587),
`MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_STARTTLS` (padrão `true` = STARTTLS obrigatório, `mail.smtp.starttls.required`; só se desliga em desenvolvimento, porque o Mailpit não oferece TLS) e `APP_SUPPORT_CONTACT` (contato do aviso de senha alterada; vazio = usa `MAIL_FROM`).
As mensagens são **texto simples** em pt-BR, montadas em código (sem motor de template): assunto, saudação com o
nome, o link, a validade ("30 minutos") e a orientação de ignorar se não foi a pessoa.

**Rationale**: SMTP é o padrão aberto, não prende a um fornecedor e atende servidor próprio, Gmail
(senha de app), Outlook/Microsoft 365, Brevo, Mailgun, Resend etc. Texto simples dispensa
biblioteca de template, evita problemas de renderização e de acessibilidade, e não tem HTML para
injetar. O nome do usuário vem de `app_user.name` e entra só no corpo (texto), nunca no assunto nem
em cabeçalhos, o que impede injeção de cabeçalho.

**Open item (operador)**: escolher a conta SMTP de produção. Dica: o domínio do app é um
subdomínio gratuito (DuckDNS), sem SPF/DKIM próprio, então **enviar por uma conta de um provedor que
assine as mensagens** (ex.: Gmail com senha de app, Microsoft 365, Brevo/Resend) dá melhor entrega
do que enviar direto do servidor. O remetente (`MAIL_FROM`) deve ser um endereço dessa conta.
Documentado em `docs/deploy.md` e `.env.example`.

**Alternatives considered**:
- API HTTP de um fornecedor (Resend, SendGrid) — prende a um fornecedor e exige cliente HTTP.
- Servidor SMTP próprio no Compose (Postfix) — mensagens cairiam em spam sem SPF/DKIM/PTR; mais
  superfície de ataque.
- HTML com template (Thymeleaf) — dependência e superfície a mais sem ganho para duas mensagens.

---

## R65. Limites de tentativas

**Decision**: três políticas novas no `RateLimiter` existente (Bucket4j + Caffeine em memória), com
os padrões abaixo, configuráveis em `app.rate-limit.*`:

| Política | Chave | Padrão | Ao exceder |
|----------|-------|--------|------------|
| `PASSWORD_RESET_EMAIL` | e-mail normalizado | 3 por hora | `202` igual, **sem enviar** |
| `PASSWORD_RESET_IP` | IP do cliente | 10 por hora | `202` igual, **sem enviar** |
| `PASSWORD_RESET_TOKEN_FAILURE` | IP do cliente | 10 por 15 min | `429` com `Retry-After` |

**Rationale**: pedidos acima do limite precisam continuar com a mesma resposta (FR-003/FR-005), senão o
limite viraria um oráculo de contas; já `check`/`confirm` com token inválido não envolvem e-mail, então
um `429` honesto é seguro (FR-011). O limite por e-mail impede inundar a caixa de alguém; o por IP
impede varrer e-mails. Só consome do limite de token quem **erra** (token inválido), como o login faz.

**Limitação conhecida**: o limite é em memória de um único processo e zera ao reiniciar — igual aos
limites de login e cadastro já existentes (R4) e suficiente para uma instância.

---

## R66. Modelo do pedido: estados, um pendente por conta e uso único

**Decision**: tabela `password_reset_request` (R-detalhes em `data-model.md`) com `status`
`PENDING | USED | INVALIDATED`, `expires_at` e `used_at`. "Vencido" é derivado (`expires_at <= agora`).
Um **índice único parcial** em `(user_id) WHERE status = 'PENDING'` garante, no banco, no máximo um
pedido pendente por conta. Ao gerar um novo, o tratador, numa transação que antes **bloqueia a linha
da conta** (`SELECT … FOR UPDATE` em `app_user`), marca o pendente anterior como `INVALIDATED` e insere o
novo. A confirmação carrega o pedido pelo hash sem bloqueio só para saber a conta, bloqueia a conta e relê o pedido com bloqueio de escrita (`PESSIMISTIC_WRITE`) — sempre na ordem conta → pedido, como o tratador, para não haver deadlock —,
confere `PENDING` e `expires_at`, marca `USED`, troca a senha e encerra as sessões, tudo na mesma
transação.

**Rationale**: o bloqueio de linha torna correto o "só um vale" e o "uso único" mesmo com
requisições simultâneas (dois confirmes ao mesmo tempo: o segundo espera e encontra `USED`), e o
índice parcial é a rede de segurança no banco. Teste de concorrência com Testcontainers prova isso.

**Alternatives considered**:
- `UPDATE … WHERE status='PENDING' AND expires_at > now() RETURNING user_id` sem bloqueio — também é
  atômico, mas a troca de senha e a invalidação de sessões ficam fora do mesmo comando e o
  JPA fica mais verboso. Mantida a leitura com bloqueio por clareza.
- Apagar a linha ao usar — perderia o estado "usado" que o spec lista e o rastro mínimo para suporte.

---

## R67. Troca da senha

**Decision**: `AppUser` ganha `changePassword(String newHash)` (hoje é imutável nesse ponto), usado
só por este fluxo. A nova senha usa **as mesmas regras do cadastro** (8–64 caracteres e no máximo 72
bytes UTF-8; constantes reaproveitadas de `RegisterRequest`) e o `PasswordEncoder` já configurado
(BCrypt custo 12). Conta de dependente nunca tem pedido: o tratador do pedido ignora `kind = DEPENDENT`
e e-mails nulos.

**Rationale**: um só lugar define a política de senha, e a troca não pode enfraquecê-la. A
confirmação (campo "Confirme a senha") é validada **no frontend**; o backend recebe só `token` e
`password`, e a falha de validação (`400`) acontece antes de consumir o link (FR-012), porque a
validação do corpo roda antes do serviço.

---

## R68. Encerrar todas as sessões da conta

**Decision**: um componente `SessionTerminator` usa o `FindByIndexNameSessionRepository`
(Spring Session JDBC), busca `findByPrincipalName(userId.toString())` e apaga cada sessão com
`deleteById`. Isto funciona porque `AuthenticatedUser.getName()` já devolve o ID do usuário e o
Spring Session grava isso em `PRINCIPAL_NAME` (V2). Roda dentro da transação da confirmação.

**Rationale**: é a forma documentada do Spring Session para "sair de todos os aparelhos"; não
exige tabela nova. Cobre também a sessão do próprio aparelho quando a pessoa pedia estando logada
(edge case do spec).

**A verificar na implementação**: se o repositório JDBC participa da transação corrente ou abre a
própria. O teste de integração decide: depois da confirmação, nenhuma linha de `SPRING_SESSION` com
aquele `PRINCIPAL_NAME` pode restar, e, em caso de falha na troca, as sessões não podem ter sido
apagadas.

---

## R69. Liberar o bloqueio de login depois da troca (FR-014)

**Decision**: o `RateLimiter` ganha `resetByKeyPrefix(policy, prefix)`, que invalida as chaves do
cache cujo texto começa com o prefixo. A chave de `LOGIN_FAILURE` é `email|ip`, então a confirmação
chama `resetByKeyPrefix(LOGIN_FAILURE, email + "|")`, limpando todos os IPs de uma vez.

**Rationale**: o bloqueio é por e-mail **e** IP; a pessoa que esqueceu a senha provavelmente errou
várias vezes e ficou bloqueada naquele aparelho. Limpar só a chave do IP que está confirmando
deixaria outros aparelhos bloqueados sem motivo. Varrer as chaves de um cache de até 100 mil itens
só ocorre na troca de senha, evento raro.

**Risco aceito**: alguém que aciona o bloqueio de uma conta de propósito ganha, em troca, a
possibilidade de a pessoa se recuperar com o próprio e-mail — não de o atacante entrar, pois o
token só existe na caixa de entrada do dono.

---

## R70. Retenção e limpeza

**Decision**: `PasswordResetPurger` (`@Scheduled`, diário, com o `@EnableScheduling` já existente)
apaga pedidos cujo `expires_at` é anterior a **7 dias** atrás. O pedido de uma conta também é apagado
junto com a conta pela FK `ON DELETE CASCADE`.

**Rationale**: os pedidos não precisam sobreviver à validade (30 minutos); sete dias deixam um rastro
curto para investigar uma reclamação sem acumular dados.

---

## R71. Aviso de senha alterada (FR-015)

**Decision**: depois do commit da confirmação, um segundo evento assíncrono envia ao e-mail da conta
uma mensagem de texto: "Sua senha foi alterada em <data e hora de Brasília>. Se não foi você,
fale com {contato}." O contato é configurável (`APP_SUPPORT_CONTACT`) e, se vazio, é o remetente (`MAIL_FROM`). Sem senha, sem link. Falha de envio só é registrada.

**Rationale**: é a forma mais barata de o dono perceber uma troca indevida. A data em horário
de Brasília usa o `eventZone` já existente. O envio **não** pode desfazer a troca: roda
depois do commit (`@TransactionalEventListener(AFTER_COMMIT)` + `@Async`).

---

## R72. Frontend

**Decision**:

- **Rotas públicas**, fora de `GuestOnly` e de `RequireAuth`: `/esqueci-senha` e `/redefinir-senha`. Fora do
  `GuestOnly` porque quem abre o link do e-mail pode estar logado no mesmo navegador (edge case do
  spec) e não deve ser jogado para a tela inicial.
- **`/esqueci-senha`**: campo E-mail; ao enviar, troca o formulário por um aviso fixo ("Se houver uma conta
  com esse e-mail, enviamos as instruções. O link vale por 30 minutos.") — o **mesmo** texto
  para qualquer e-mail válido —, com "Voltar para entrar".
- **`/redefinir-senha`**: lê o fragmento, apaga-o do endereço, chama `check` ao abrir; token ruim
  mostra "Este link não vale mais" com botão "Pedir um novo link"; token bom mostra Nova senha +
  Confirmar senha (zod: mesmas regras do cadastro + confirmação igual). Sucesso navega para `/entrar`
  com `state: { senhaRedefinida: true }`, e o `LoginPage` mostra um `Notice` de sucesso.
- **`LoginPage`**: ganha o link "Esqueci minha senha" (alvo de 44 px). O teste que hoje afirma
  que o atalho **não** existe (FR-006 da 001) passa a afirmar que existe.
- Os formulários usam os componentes `ui/*` e o `AuthLayout` da 005; o texto do token nunca é
  renderizado nem registrado.

**Rationale**: reaproveita o padrão das telas de entrar/cadastro, sem biblioteca nova.

---

## R73. Configuração, Compose e desenvolvimento local

**Decision**:

- Variáveis novas no `compose.yaml`/`.env.example`: `APP_PUBLIC_URL` (base do link; padrão
  `http://localhost:8080`; em produção `https://${AMIGO_DOMAIN}`), `MAIL_HOST`, `MAIL_PORT`,
  `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_STARTTLS` (padrão `true`; `false` só com o Mailpit local) e `APP_SUPPORT_CONTACT`. Todas opcionais para subir; sem `MAIL_HOST` entra o
  mailer de log (R64). `APP_PUBLIC_URL` precisa ser a URL pública real, porque é o endereço que vai
  no link.
- Para ver os e-mails em desenvolvimento: serviço **Mailpit** no `compose.yaml` sob o *profile* `mail-dev`
  (`docker compose --profile mail-dev up`), SMTP na porta 1025 e interface web na 8025, **com a tag
  da imagem fixada** na implementação (Princípio VII) e sem publicar nada em produção, onde o perfil
  não é ativado.
- `docs/deploy.md` ganha a seção "E-mail" com as variáveis e um teste de envio.

**Rationale**: o `compose.prod.yaml` só sobrepõe rede e portas do frontend, então as variáveis
passam pelo `.env` do servidor sem tocar no workflow de deploy. O perfil opcional mantém o
`docker compose up` simples (Princípio VII) e deixa a validação manual do e-mail local sem SMTP real.

---

## R74. Governança: constituição e feature 001

**Decision**:

1. **Emenda 1.3.0 → 1.4.0 (MINOR)** do Princípio III, via `/speckit-constitution`: a lista de rotas
   públicas passa a incluir `POST /api/v1/auth/password-reset/{request,check,confirm}`, mantendo a
   proibição de expor dados de usuários ou grupos. Entra no mesmo PR, com Sync Impact Report.
2. **Nota de substituição** no FR-006 da feature 001, no mesmo formato da nota que a 002 deixou no
   FR-019: "Alterado pela feature 006: a tela de login oferece 'Esqueci minha senha'."
3. O texto "Fora do escopo: recuperação de senha" das specs 001 (Assumptions) também ganha a nota.

**Rationale**: a constituição prevalece; a mudança precisa ser deliberada e rastreável.

---

## R75. Estratégia de testes

**Decision** (testes primeiro nas regras críticas, Princípio IV):

- **Unitários**: `PasswordResetToken` (entropia, formato, hash estável); `PasswordResetService`
  (token válido, vencido, usado, invalidado, desconhecido; senha fraca não consome; erro único para
  todos os motivos inválidos); relógio fixo (`Clock`) para a expiração de 30 min; `RateLimiter`
  com `resetByKeyPrefix`.
- **Integração com PostgreSQL real**: fluxo completo com um `PasswordResetMailer` falso que captura a
  mensagem; a resposta do pedido é **byte a byte igual** para e-mail com conta, sem conta e acima do
  limite; novo pedido invalida o anterior; **dois `confirm` simultâneos: só um vence**; sessões da
  conta somem de `SPRING_SESSION`; login antigo falha e o novo funciona; bloqueio de login
  liberado; o sorteio, os grupos e os dependentes da conta permanecem iguais (FR-018, Princípio I).
- **Logs**: captura do log em todo o fluxo e verificação de que o token, a senha e o e-mail completo
  não aparecem (FR-017).
- **Frontend (Vitest + MSW)**: as duas telas e o `LoginPage` (atalho, aviso de sucesso); o fragmento
  é apagado do endereço; o token nunca é enviado em URL.
- **Manual**: roteiro do `quickstart.md` com Mailpit a 360 px e a 1280 px.
