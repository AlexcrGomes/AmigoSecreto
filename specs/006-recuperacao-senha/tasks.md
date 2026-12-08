---

description: "Lista de tarefas da feature 006 — recuperação de senha"
---

# Tasks: Recuperação de senha

**Input**: Design documents from `/specs/006-recuperacao-senha/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/](./contracts/), [quickstart.md](./quickstart.md)

**Tests**: **OBRIGATÓRIOS** (Constituição IV). Em cada fase, as tarefas de teste vêm **antes** da
implementação e MUST falhar antes do código existir (Red → Green → Refactor). Backend: JUnit 5 +
Mockito + AssertJ, integração com PostgreSQL real via Testcontainers. Frontend: Vitest + React
Testing Library + MSW. Gate de cobertura: 80% de linhas nas camadas de serviço/domínio e na lógica do
frontend.

**Organization**: tarefas agrupadas por história de usuário (US1–US3 da spec).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: pode rodar em paralelo (arquivos diferentes, sem dependência de tarefa incompleta)
- **[Story]**: história de usuário da tarefa (US1, US2, US3)

## Path Conventions

- Backend: `backend/src/main/java/br/com/amigosecreto/…` e `backend/src/test/java/br/com/amigosecreto/…`
  (testes unitários ao lado do pacote; integração em `integration/`, web em `web/`)
- Módulo novo: `backend/src/main/java/br/com/amigosecreto/passwordreset/` (abreviado abaixo como
  `passwordreset/`)
- Frontend: `frontend/src/…`; testes ao lado do código (`*.test.ts(x)`)
- Docker roda **no WSL**; comandos oficiais de teste em "Como rodar os testes" do `README.md`
  (backend `mvn -B verify` em container Maven; frontend `npm run lint && npm run format:check &&
  npm run test:coverage` em container Node)

## Regras transversais (valem para TODAS as tarefas)

- **Anti-enumeração** (FR-003, research R63): o pedido responde `202` sem corpo, igual e com o mesmo
  caminho de código, exista ou não a conta, seja dependente ou o limite esteja estourado. Nada de
  `sleep` artificial.
- **O token em claro só existe** no e-mail, na memória durante a geração e no corpo de `POST`;
  **nunca** em URL enviada ao servidor, em log, em exceção, em `toString()`, em `localStorage` nem em
  mensagem de erro (FR-009, FR-017, research R61/R62). No banco, só o SHA-256 em hexadecimal.
- **Logs**: só o ID do usuário (UUID) e o tipo da exceção; **nunca** token, senha, link ou e-mail
  completo (FR-017).
- **Mesma política de senha do cadastro** (8–64 caracteres, no máximo 72 bytes UTF-8), reaproveitando
  as constantes de `RegisterRequest`; a senha é gravada pelo `PasswordEncoder` existente (BCrypt 12).
- **Só contas** recebem pedido: `AppUserKind.DEPENDENT` e e-mail nulo são ignorados (data-model §3).
- **Datas em UTC**, sempre pelo `Clock` injetado (testes com relógio fixo); horário de Brasília só na
  mensagem de aviso, pelo `eventZone` existente.
- **Sigilo** (Constituição I): nenhuma tarefa lê ou escreve grupos, participações, dependentes ou
  pares do sorteio (FR-018).
- **Sem dependências novas** além de `spring-boot-starter-mail` (R64); nada de template de e-mail.
- **Segredos só por ambiente**: `MAIL_PASSWORD` etc. nunca versionados; `.env.example` só com chaves
  vazias ou valores de exemplo.
- Telas: 360px sem rolagem horizontal, alvos ≥ 44×44px, rótulos e erros claros, estados de
  carregamento/sucesso/erro, pt-BR, componentes `components/ui/*` e `AuthLayout` da 005.

---

## Phase 1: Setup (Shared Infrastructure)

- [X] T001 Confirmar a base: na branch `006-recuperacao-senha`, rodar o backend (`mvn -B verify`) e o frontend (`npm run lint && npm run format:check && npx tsc -b && npm run test:coverage && npm run build`) nos containers e registrar que tudo está verde antes de mudar código
- [X] T002 Emendar a constituição pelo `/speckit-constitution` (**antes de liberar as rotas em T019**, para o código nunca contradizer o Princípio III): Princípio III passa a listar `POST /api/v1/auth/password-reset/{request,check,confirm}` entre as rotas públicas, versão **1.3.0 → 1.4.0** (MINOR), com Sync Impact Report, na mesma PR — research R74
- [X] T003 Adicionar `spring-boot-starter-mail` em `backend/pom.xml` `dependencies`, **sem versão** (gerenciada pelo Spring Boot 4.1.2); conferir que o build, o Spotless e a varredura de dependências do CI continuam passando e que o `read_only` da imagem não é afetado (research R64)
- [X] T004 [P] Configurar `backend/src/main/resources/application.yml`: `app.public-base-url: ${APP_PUBLIC_URL:http://localhost:8080}`; `app.mail.host: ${MAIL_HOST:}`, `app.mail.port: ${MAIL_PORT:587}`, `app.mail.username: ${MAIL_USERNAME:}`, `app.mail.password: ${MAIL_PASSWORD:}`, `app.mail.from: ${MAIL_FROM:}`, `app.mail.starttls: ${MAIL_STARTTLS:true}` (STARTTLS obrigatório quando houver host; só se desliga em desenvolvimento, porque o Mailpit não oferece TLS) e `app.support-contact: ${APP_SUPPORT_CONTACT:}` (contato citado no aviso de senha alterada; vazio = usa `app.mail.from`); `app.rate-limit.password-reset-email` (capacity 3, window 1h), `password-reset-ip` (capacity 10, window 1h) e `password-reset-token-failure` (capacity 10, window 15m) — research R64, R65; no perfil `test`, valores que não atrapalhem os testes de integração (o limite real é coberto por teste próprio)
- [X] T005 [P] Criar `backend/src/main/resources/db/migration/V9__password_reset.sql` exatamente como o esboço de [data-model.md](./data-model.md) §5: `password_reset_request` com `id uuid PRIMARY KEY`, `user_id uuid NOT NULL REFERENCES app_user (id) ON DELETE CASCADE`, `token_hash varchar(64) NOT NULL` (mais `ck_password_reset_token_hash CHECK (char_length(token_hash) = 64)`; `char(64)` daria atrito na validação do Hibernate), `status varchar(11) NOT NULL`, `created_at timestamptz NOT NULL`, `expires_at timestamptz NOT NULL`, `used_at timestamptz`; restrições `uq_password_reset_token_hash UNIQUE (token_hash)`, `ck_password_reset_status CHECK (status IN ('PENDING','USED','INVALIDATED'))`, `ck_password_reset_expiry CHECK (expires_at > created_at)`, `ck_password_reset_used CHECK ((status = 'USED') = (used_at IS NOT NULL))`; índice único parcial `uq_password_reset_one_pending ON (user_id) WHERE status = 'PENDING'` e `ix_password_reset_expires_at ON (expires_at)`

---

## Phase 2: Foundational (Blocking Prerequisites)

**Purpose**: token, limites, entidade, e-mail, execução assíncrona e rotas públicas — tudo o que as três histórias compartilham.

**⚠️ CRITICAL**: nenhuma história começa antes desta fase terminar.

### Tests (escrever primeiro e ver falhar)

- [X] T006 [P] Teste unitário `backend/src/test/java/br/com/amigosecreto/passwordreset/PasswordResetTokenTest.java`: o token tem 43 caracteres base64url sem preenchimento (32 bytes); mil tokens gerados são todos distintos; `hash(token)` é SHA-256 em hexadecimal minúsculo de 64 caracteres, determinístico, e diferente do token; hash de entrada vazia ou nula é recusado; `toString()` não contém o token (research R61)
- [X] T007 [P] Atualizar `backend/src/test/java/br/com/amigosecreto/ratelimit/RateLimiterTest.java` (que hoje constrói `RateLimitProperties`): as três políticas novas respeitam capacidade e janela; `resetByKeyPrefix(LOGIN_FAILURE, "ana@x.com|")` libera as chaves `ana@x.com|1.1.1.1` e `ana@x.com|2.2.2.2` e **não** mexe em `bia@x.com|1.1.1.1` nem em `ana@x.com.br|1.1.1.1` (o prefixo inclui o `|`) — research R65, R69
- [X] T008 [P] Atualizar `backend/src/test/java/br/com/amigosecreto/auth/AppUserTest.java`: `changePassword(hash)` troca o hash de uma conta; recusa hash nulo ou em branco; em **dependente** lança `IllegalStateException`; `toString()` continua sem o hash (research R67)
- [X] T009 [P] Teste de migração `backend/src/test/java/br/com/amigosecreto/integration/MigrationV9IT.java` (padrão de `MigrationV8IT`): `token_hash` duplicado é recusado; dois `PENDING` da mesma conta são recusados, mas um `PENDING` com vários `USED`/`INVALIDATED` é aceito; `status` fora de `PENDING|USED|INVALIDATED` é recusado; `expires_at <= created_at` é recusado; `USED` sem `used_at` e `PENDING` com `used_at` são recusados; apagar a conta apaga os pedidos (`ON DELETE CASCADE`)
- [X] T010 [P] Teste unitário `backend/src/test/java/br/com/amigosecreto/passwordreset/SmtpPasswordResetMailerTest.java` (Mockito no `JavaMailSender`, capturando a `MimeMessage`): mensagem de redefinição com assunto "Redefinição de senha — Amigo Secreto", saudação com o nome, o link `…/redefinir-senha#token=<token>` montado a partir de `app.public-base-url`, "30 minutos", "uso único" e a orientação de ignorar; mensagem de aviso com assunto "Sua senha foi alterada — Amigo Secreto", data e hora de Brasília, **sem** senha e **sem** link, e com a orientação "Se não foi você, fale com {contato}" (`app.support-contact`, ou `app.mail.from` quando vazio); um nome com `\r\n` não injeta cabeçalho (o nome só entra no corpo, nunca no assunto nem em cabeçalhos); `LoggingPasswordResetMailer` registra "e-mail não configurado" **sem** o link e sem o e-mail do destinatário (research R64, R71)
- [X] T011 [P] Atualizar `backend/src/test/java/br/com/amigosecreto/web/SecurityConfigTest.java`: `POST /api/v1/auth/password-reset/request`, `/check` e `/confirm` são alcançáveis sem sessão (com CSRF); sem o token CSRF respondem `403 csrf-invalid`; `GET` nessas rotas e qualquer outra rota nova continuam exigindo autenticação (Constituição III)
- [X] T012 [P] Atualizar `backend/src/test/java/br/com/amigosecreto/common/GlobalExceptionHandlerTest.java`: `ResetLinkInvalidException` vira `422` `application/problem+json` com `type` `/problems/reset-link-invalid` e `detail` "Este link não vale mais. Peça um novo.", **idêntico** para qualquer motivo interno

### Implementation

- [X] T013 [P] Criar `passwordreset/PasswordResetToken.java`: `generate()` com `SecureRandom` (32 bytes, base64url sem preenchimento) e `hash(String)` SHA-256 em hexadecimal minúsculo (research R61); sem `toString()` que exponha o valor
- [X] T014 Estender `backend/src/main/java/br/com/amigosecreto/ratelimit/`: `RateLimitPolicy` ganha `PASSWORD_RESET_EMAIL` (chave: e-mail normalizado), `PASSWORD_RESET_IP` (chave: IP) e `PASSWORD_RESET_TOKEN_FAILURE` (chave: IP); `RateLimitProperties` ganha os três `Limit` (todos obrigatórios, como os atuais) e o `forPolicy`; `RateLimiter.resetByKeyPrefix(policy, prefix)` invalida as chaves do cache que começam com o prefixo (research R65, R69); ajustar os construtores nos testes existentes
- [X] T015 [P] Adicionar `changePassword(String newHash)` em `backend/src/main/java/br/com/amigosecreto/auth/AppUser.java` (só conta; recusa nulo/em branco e dependente; sem expor o hash no `toString()`) — research R67
- [X] T016 [P] Criar `passwordreset/PasswordResetStatus.java` (`PENDING`, `USED`, `INVALIDATED`), `passwordreset/PasswordResetRequest.java` (entidade de `password_reset_request`, ID gerado pela aplicação como `AppUser`, `Persistable`, `toString()` sem o hash) e `passwordreset/PasswordResetRequestRepository.java` com: busca por `token_hash` sem bloqueio e com `PESSIMISTIC_WRITE`, marcar como `INVALIDATED` os `PENDING` de uma conta, e `deleteByExpiresAtBefore(Instant)`; e, em `backend/src/main/java/br/com/amigosecreto/auth/AppUserRepository.java`, `findByEmailForUpdate(String)` e `findByIdForUpdate(UUID)` com `@Lock(PESSIMISTIC_WRITE)` (data-model §1–§3, research R66)
- [X] T017 Criar `passwordreset/PasswordResetMailer.java` (interface: `sendResetLink(AppUser, String token)` e `sendPasswordChanged(AppUser, Instant)`), `SmtpPasswordResetMailer.java` (`JavaMailSender`, texto simples em pt-BR, link `{app.public-base-url}/redefinir-senha#token={token}`, data em horário de Brasília), `LoggingPasswordResetMailer.java` e uma `@Configuration` que escolhe o SMTP quando `app.mail.host` não está vazio e o de log caso contrário, com STARTTLS obrigatório por padrão (`app.mail.starttls`, desligável só em desenvolvimento para o Mailpit) e `app.mail.from` como remetente; o aviso de senha alterada cita `app.support-contact` (ou `app.mail.from` se vazio) (research R64, R71); o app **sobe** sem SMTP
- [X] T018 [P] Criar `backend/src/main/java/br/com/amigosecreto/config/AsyncConfig.java`: `@EnableAsync` com executor de threads virtuais para os tratadores assíncronos; erro não tratado vira log só com a classe da exceção (research R63)
- [X] T019 Em `backend/src/main/java/br/com/amigosecreto/config/SecurityConfig.java`, liberar `POST /api/v1/auth/password-reset/request`, `/check` e `/confirm` ao lado de cadastro e login, mantendo CSRF e o restante autenticado; comentário apontando a emenda da Constituição III (T002)
- [X] T020 [P] Criar `backend/src/main/java/br/com/amigosecreto/passwordreset/ResetLinkInvalidException.java` (estende `UnprocessableException`, `type` `reset-link-invalid`, detalhe único "Este link não vale mais. Peça um novo.") — FR-010

**Checkpoint**: migração aplicada, token, limites, entidade, mailer, execução assíncrona e rotas públicas prontos; testes das tarefas T006–T012 verdes.

---

## Phase 3: User Story 1 — Pedir a redefinição pelo e-mail (Priority: P1) 🎯 MVP (parte 1)

**Goal**: quem esqueceu a senha informa o e-mail e recebe o link; a tela responde igual para qualquer
e-mail.

**Independent Test**: pedir para um e-mail cadastrado e ver a mensagem chegar (Mailpit); pedir para um
e-mail sem conta e ver a mesma resposta na tela, sem nenhuma mensagem.

### Tests for User Story 1 (escrever primeiro e ver falhar) ⚠️

- [X] T021 [P] [US1] Teste unitário `backend/src/test/java/br/com/amigosecreto/passwordreset/PasswordResetRequestHandlerTest.java` (Mockito, `Clock` fixo): conta existente → invalida o `PENDING` anterior, grava um novo com `expires_at = agora + 30 min`, status `PENDING`, **só o hash** do token, e chama `sendResetLink` com o token em claro; e-mail inexistente, **dependente** e conta sem e-mail → não grava nem envia; falha do mailer → só registra log (sem token, link nem e-mail) e **não** apaga o pedido gravado; o e-mail vem normalizado (`AppUser.normalizeEmail`) — FR-002, FR-008, FR-017
- [X] T022 [P] [US1] Teste web `backend/src/test/java/br/com/amigosecreto/web/PasswordResetControllerWebTest.java` (MockMvc, padrão de `AuthControllerWebTest`) para `POST /auth/password-reset/request`: `202` sem corpo para e-mail válido; `400 validation-error` (com `errors` por campo) para e-mail em branco, sem `@` ou com mais de 254 caracteres, sem publicar nenhum evento; espaços nas pontas e maiúsculas são normalizados antes do evento; mesma resposta (status, cabeçalhos relevantes e corpo) para qualquer e-mail válido — FR-003, FR-004
- [X] T023 [P] [US1] Teste de integração `backend/src/test/java/br/com/amigosecreto/integration/PasswordResetRequestFlowIT.java` (Testcontainers, `PasswordResetMailer` falso que captura as mensagens): com conta → exatamente 1 mensagem com link no formato `…/redefinir-senha#token=<43 caracteres>` e o banco guarda só o hash; sem conta → nenhuma mensagem; a resposta de e-mail com conta, sem conta e de dependente é **byte a byte igual**; um segundo pedido da mesma conta deixa só o último `PENDING` (o primeiro vira `INVALIDATED`); pedido sem token CSRF → `403`
- [X] T024 [P] [US1] Teste `frontend/src/pages/ForgotPasswordPage.test.tsx` (RTL + MSW, padrão de `LoginPage.test.tsx`): e-mail inválido → erro no campo e **nenhuma chamada**; e-mail válido → `POST /api/v1/auth/password-reset/request` com `{ email }` e o formulário é trocado pelo aviso fixo "Se houver uma conta com esse e-mail, enviamos as instruções. O link vale por 30 minutos. Confira também a caixa de spam."; o **mesmo** texto para qualquer e-mail; botão em carregamento enquanto envia; falha de rede ou `5xx` → "Não foi possível enviar agora. Tente de novo." com o formulário mantido; "Voltar para entrar" sempre presente (US1-1 a US1-4)
- [X] T025 [P] [US1] Atualizar `frontend/src/pages/LoginPage.test.tsx` e `frontend/src/pages/RegisterPage.test.tsx`: a asserção que hoje afirma que o atalho "esqueci minha senha" **não** existe (FR-006 da 001) passa a afirmar que o link "Esqueci minha senha" existe em `/entrar`, aponta para `/esqueci-senha` e tem alvo de toque de 44px
- [X] T026 [P] [US1] Atualizar `frontend/src/lib/schemas.test.ts`: `forgotPasswordSchema` aceita e-mail válido (com espaços nas pontas aparados), recusa vazio, inválido e acima de 254 caracteres com a mensagem "Informe um e-mail válido."

### Implementation for User Story 1

- [X] T027 [US1] Criar `passwordreset/dto/ForgotPasswordRequest.java` (`@NotBlank`, `@Email`, `@Size(max = 254)` com `RegisterRequest.EMAIL_MESSAGE`, e-mail aparado como em `RegisterRequest`) e `passwordreset/PasswordResetRequested.java` (evento com o e-mail já normalizado)
- [X] T028 [US1] Criar `passwordreset/PasswordResetRequestHandler.java`: `@Async @EventListener`, numa transação própria que **bloqueia a linha da conta** (`AppUserRepository.findByEmailForUpdate`, que também busca a conta por e-mail; dependentes são ignorados; **a conta é sempre bloqueada antes do pedido**, research R66), invalida o `PENDING` anterior, grava o novo pedido (30 min, só o hash) e envia pelo `PasswordResetMailer`; falhas só viram log de nível WARN com o ID do usuário e a classe da exceção — research R63, R66
- [X] T029 [US1] Criar `passwordreset/PasswordResetService.java` (`request(email)`: normaliza e publica `PasswordResetRequested`, sem consultar o banco) e `passwordreset/PasswordResetController.java` (`@RequestMapping("/api/v1/auth/password-reset")`, `POST /request` → `202` sem corpo, `@Valid`) — sem limites ainda (entram em T054)
- [X] T030 [P] [US1] Em `frontend/src/api/auth.ts`, adicionar `forgotPassword(data: ForgotPasswordInput): Promise<void>` (`POST /auth/password-reset/request`)
- [X] T031 [P] [US1] Em `frontend/src/lib/schemas.ts`, adicionar `forgotPasswordSchema` (reaproveitando o `email` existente) e o tipo `ForgotPasswordInput`
- [X] T032 [US1] Criar `frontend/src/pages/ForgotPasswordPage.tsx` conforme [contracts/ui-routes.md](./contracts/ui-routes.md) (`AuthLayout`, `Input` e `Button` de `components/ui`, `Notice` para o aviso e o erro, `autoComplete="email"`, sem revelar se a conta existe)
- [X] T033 [US1] Em `frontend/src/pages/LoginPage.tsx`, adicionar o link "Esqueci minha senha" (alvo de 44px) e atualizar o comentário "sem esqueci minha senha"; em `frontend/src/App.tsx`, registrar `/esqueci-senha` como rota **pública**, fora de `GuestOnly` e de `RequireAuth`
- [X] T034 [P] [US1] Configuração de execução: em `compose.yaml` passar ao backend `APP_PUBLIC_URL`, `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM`, `MAIL_STARTTLS` (padrão `true`) e `APP_SUPPORT_CONTACT` (todos opcionais) e adicionar o serviço **Mailpit** sob o profile `mail-dev` (SMTP 1025, interface 8025), **com a tag da imagem fixada** (conferir a versão estável no Docker Hub) e sem publicar porta fora do profile; documentar as variáveis em `.env.example` (valores vazios ou de exemplo, sem segredos), com a observação de que o Mailpit local exige `MAIL_STARTTLS=false` — research R73

**Checkpoint**: US1 funcional e testável sozinha: o pedido gera o link e o e-mail chega; a tela responde igual para qualquer e-mail.

---

## Phase 4: User Story 2 — Definir a nova senha pelo link (Priority: P1) 🎯 MVP (parte 2)

**Goal**: o link abre a tela de nova senha; a senha é trocada, o link morre, as sessões da conta são encerradas e o bloqueio de login é liberado.

**Independent Test**: com o link de um pedido, definir uma senha nova, entrar com ela, ver a antiga falhar e o mesmo link não funcionar de novo.

### Tests for User Story 2 (escrever primeiro e ver falhar) ⚠️

- [X] T035 [P] [US2] Teste unitário `backend/src/test/java/br/com/amigosecreto/passwordreset/PasswordResetServiceConfirmTest.java` (Mockito, `Clock` fixo): `check` e `confirm` com token válido passam; **expirado** (vale em `expires_at - 1s`, não vale em `expires_at`), `USED`, `INVALIDATED` e desconhecido lançam **a mesma** `ResetLinkInvalidException`; `check` não altera o pedido; `confirm` marca `USED` com `used_at = agora`, grava o hash do `PasswordEncoder` (não a senha), chama `SessionTerminator` com o ID da conta e `RateLimiter.resetByKeyPrefix(LOGIN_FAILURE, email + "|")`; senha acima de 72 bytes é recusada antes de consumir o link; nenhum log contém token ou senha — FR-006, FR-007, FR-010, FR-013, FR-014
- [X] T036 [P] [US2] Teste unitário `backend/src/test/java/br/com/amigosecreto/passwordreset/SessionTerminatorTest.java` (Mockito no `FindByIndexNameSessionRepository`): apaga **todas** as sessões de `findByPrincipalName(userId.toString())` e nenhuma de outro usuário; sem sessões não faz nada (research R68)
- [X] T037 [P] [US2] Teste de integração `backend/src/test/java/br/com/amigosecreto/integration/PasswordResetConfirmFlowIT.java` (Testcontainers, mailer falso): fluxo completo pedido → `check` `204` → `confirm` `204`; a senha **antiga** falha no login e a **nova** funciona; o mesmo link de novo → `422 reset-link-invalid`; `confirm` com senha de 5 caracteres → `400` **e o link continua valendo**; `confirm` não devolve `Set-Cookie` de sessão (não faz login automático); depois da troca **não resta nenhuma linha** em `SPRING_SESSION` com o `PRINCIPAL_NAME` da conta (duas sessões abertas antes) e, se a troca falhar (forçar com um `@MockitoSpyBean` de `RateLimiter` cuja `resetByKeyPrefix` lança exceção — ela roda depois de `SessionTerminator.terminateAll` em T044), as sessões **continuam** e o link continua `PENDING` (verifica a participação na transação — research R68); a conta bloqueada por 5 senhas erradas volta a logar logo após a troca; **dois `confirm` simultâneos com o mesmo link → só um `204`, o outro `422`**, e um **novo pedido da mesma conta concorrente com um `confirm`**, repetido várias vezes, nunca dá deadlock nem `500` (ordem de bloqueio única, research R66); link vencido (relógio avançado 30 min) → `422`
- [X] T038 [P] [US2] Teste de integração `backend/src/test/java/br/com/amigosecreto/integration/PasswordResetSecrecyIT.java` (padrão de `SecrecyIT`): numa conta com grupo sorteado e dependente, a troca de senha deixa participações, dependentes e o resultado do sorteio **idênticos** e outro usuário continua sem ver o par dessa conta; nenhuma das três rotas públicas devolve dado de usuário, grupo ou sorteio (FR-016, FR-018, Constituição I)
- [X] T039 [P] [US2] Teste `frontend/src/pages/ResetPasswordPage.test.tsx` (RTL + MSW): lê o token do fragmento `#token=…` e **apaga o fragmento do endereço** (`history.replaceState`); chama `POST /password-reset/check` ao abrir, com o token no **corpo** (nunca na URL), mostrando carregamento; sem token no fragmento ou `422` → "Este link não vale mais…" com "Pedir um novo link" (→ `/esqueci-senha`) e "Voltar para entrar"; `429` → mensagem do limite com a espera; link válido → campos "Nova senha" e "Confirmar nova senha" com `autocomplete="new-password"`; senha curta ou confirmação diferente → erro no campo e nenhuma chamada; `204` → vai para `/entrar` com o aviso de sucesso; `422` ao enviar → estado de link inválido; `400` → mensagem no campo; rede/`5xx` → erro no topo sem perder o digitado; o token nunca é renderizado nem gravado em `localStorage`/`sessionStorage`
- [X] T040 [P] [US2] Atualizar `frontend/src/lib/schemas.test.ts`: `resetPasswordSchema` exige 8–64 caracteres e no máximo 72 bytes (mesmas mensagens do cadastro), recusa confirmação diferente com "As senhas não conferem." e aceita senhas iguais e válidas
- [X] T041 [P] [US2] Atualizar `frontend/src/pages/LoginPage.test.tsx`: com `location.state.senhaRedefinida` o topo mostra o aviso de sucesso "Senha alterada. Entre com a nova senha."; sem o estado, o aviso não aparece

### Implementation for User Story 2

- [X] T042 [P] [US2] Criar `passwordreset/dto/CheckResetTokenRequest.java` (`token`: `@NotBlank`, `@Size(max = 64)`) e `passwordreset/dto/ResetPasswordRequest.java` (`token` igual; `password`: `@NotNull`, `@Size(min = 8, max = 64)` e `@MaxUtf8Bytes(72)` com as constantes e mensagens de `RegisterRequest`; `toString()` sem token nem senha)
- [X] T043 [P] [US2] Criar `passwordreset/SessionTerminator.java`: `terminateAll(UUID userId)` com `FindByIndexNameSessionRepository` — `findByPrincipalName(userId.toString())` e `deleteById` de cada uma (research R68)
- [X] T044 [US2] Em `passwordreset/PasswordResetService.java`, adicionar `check(token)` e `confirm(token, password)`: calcula o hash do token (`check` só lê, sem bloqueios); em `confirm`, carrega o pedido **sem bloqueio** só para obter a conta, bloqueia a conta (`findByIdForUpdate`) e **relê o pedido com `PESSIMISTIC_WRITE`** (ordem única conta → pedido, igual à do tratador em T028, research R66), exige `PENDING` e `expires_at > agora`, senão lança `ResetLinkInvalidException`; em `confirm`, na **mesma transação**, marca `USED`/`used_at`, chama `AppUser.changePassword(passwordEncoder.encode(...))`, `SessionTerminator.terminateAll` e `RateLimiter.resetByKeyPrefix(LOGIN_FAILURE, email + "|")` — FR-006, FR-007, FR-013, FR-014
- [X] T045 [US2] Em `passwordreset/PasswordResetController.java`, adicionar `POST /check` (`204`) e `POST /confirm` (`204`), `@Valid` nos corpos (a validação da senha roda **antes** do serviço, então `400` não consome o link) e sem criar sessão
- [X] T046 [P] [US2] Em `frontend/src/api/auth.ts`, adicionar `checkResetToken(token)` e `resetPassword({ token, password })` (`POST /auth/password-reset/check` e `/confirm`, token só no corpo)
- [X] T047 [P] [US2] Em `frontend/src/lib/schemas.ts`, adicionar `resetPasswordSchema` (`password` com as regras do `registerSchema`, `confirmPassword` igual, mensagem "As senhas não conferem.") e o tipo `ResetPasswordInput`
- [X] T048 [US2] Criar `frontend/src/pages/ResetPasswordPage.tsx` conforme [contracts/ui-routes.md](./contracts/ui-routes.md): lê o fragmento, apaga-o do endereço, confere o link ao abrir, mostra "link inválido" ou o formulário, com os estados de carregamento, erro e sucesso; o token fica só em memória
- [X] T049 [US2] Em `frontend/src/App.tsx`, registrar `/redefinir-senha` como rota **pública** (fora de `GuestOnly` e de `RequireAuth`, para quem abre o link já logado não ser desviado) e, em `frontend/src/pages/LoginPage.tsx`, mostrar o aviso de sucesso ao chegar com `state.senhaRedefinida`

**Checkpoint**: US1 + US2 entregam a recuperação completa — **MVP**. Quem esqueceu a senha recupera o acesso de ponta a ponta.

---

## Phase 5: User Story 3 — Proteção contra abuso e aviso ao dono da conta (Priority: P2)

**Goal**: pedidos e tentativas limitados, apenas o link mais recente vale e o dono é avisado por e-mail quando a senha muda.

**Independent Test**: pedir várias vezes para o mesmo e-mail e conferir o limite com resposta igual; errar links até o `429`; trocar a senha e receber o aviso.

### Tests for User Story 3 (escrever primeiro e ver falhar) ⚠️

- [X] T050 [P] [US3] Teste de integração `backend/src/test/java/br/com/amigosecreto/integration/PasswordResetRateLimitIT.java` (Testcontainers): o 4º pedido por hora para o mesmo e-mail responde `202` **igual** aos anteriores mas **não envia** mensagem; o 11º pedido por hora do mesmo IP (e-mails diferentes) também; com limite estourado a resposta continua byte a byte igual à de e-mail sem conta; 10 links inválidos em `check`/`confirm` do mesmo IP em 15 minutos → o seguinte responde `429 rate-limited` com `Retry-After`, e um link **válido** com o IP já bloqueado também é recusado até a janela passar; tentativas de links válidos não consomem o limite de falhas — FR-005, FR-011
- [X] T051 [P] [US3] Teste `backend/src/test/java/br/com/amigosecreto/integration/PasswordResetNoticeIT.java` (Testcontainers, mailer falso): depois de uma troca bem-sucedida o dono recebe **uma** mensagem de aviso (data e hora de Brasília, sem senha e sem link); o aviso só sai **depois do commit** (troca que falha — link inválido, senha curta — não envia nada); falha do mailer no aviso não desfaz a troca; o pedido de redefinição seguinte invalida o anterior (US3-2) — FR-008, FR-015
- [X] T052 [P] [US3] Teste `backend/src/test/java/br/com/amigosecreto/passwordreset/PasswordResetPurgerTest.java` (+ caso com PostgreSQL em `integration/` se necessário): apaga só os pedidos com `expires_at` anterior a 7 dias atrás (qualquer status) e preserva os mais novos — research R70
- [X] T053 [P] [US3] Teste de logs `backend/src/test/java/br/com/amigosecreto/integration/PasswordResetLogsIT.java`: captura o log (Logback `ListAppender`) durante o fluxo inteiro — pedido, `check`, `confirm`, links inválidos, falha do mailer — e verifica que **nenhuma** linha contém o token, a senha, o link ou o e-mail completo do usuário (FR-017)

### Implementation for User Story 3

- [X] T054 [US3] Em `passwordreset/PasswordResetService.java` (`request`), aplicar `RateLimiter.consume` de `PASSWORD_RESET_IP` (chave: IP do cliente) e `PASSWORD_RESET_EMAIL` (chave: e-mail normalizado) **capturando `RateLimitExceededException` e seguindo como se nada tivesse acontecido** (não publica o evento, responde o mesmo `202`); o controller passa `request.getRemoteAddr()` como o `AuthController` — research R65
- [X] T055 [US3] Em `passwordreset/PasswordResetService.java` (`check` e `confirm`), chamar `ensureNotExhausted(PASSWORD_RESET_TOKEN_FAILURE, ip)` antes de tudo e `consume` a cada `ResetLinkInvalidException`, deixando propagar o `429` com `Retry-After`
- [X] T056 [US3] Aviso de senha alterada: publicar um evento `PasswordChanged` ao fim de `confirm` e tratá-lo com `@TransactionalEventListener(AFTER_COMMIT)` + `@Async`, chamando `PasswordResetMailer.sendPasswordChanged` (falha só vira log) — research R71
- [X] T057 [P] [US3] Criar `passwordreset/PasswordResetPurger.java`: `@Scheduled` diário que chama `deleteByExpiresAtBefore(agora - 7 dias)` (o `@EnableScheduling` já existe) — research R70

**Checkpoint**: as três histórias funcionando e testadas de forma independente.

---

## Phase 6: Polish & Cross-Cutting Concerns

- [X] T058 [P] Notas de substituição: no FR-006 de `specs/001-amigo-secreto-sorteio/spec.md` ("Alterado pela feature 006: a tela de login oferece 'Esqueci minha senha'", mesmo formato da nota da 002), na linha "recuperação de senha" fora do escopo (Assumptions) e nos pontos equivalentes de `specs/001-amigo-secreto-sorteio/contracts/ui-routes.md` e `quickstart.md`
- [X] T059 [P] Documentar: seção "E-mail" em `docs/deploy.md` (variáveis `APP_PUBLIC_URL` e `MAIL_*`, escolha da conta SMTP e remetente, teste de envio, comportamento sem SMTP), trecho em `README.md` sobre a recuperação de senha e o profile `mail-dev`, e regra do fragmento do token em `CONTRIBUTING.md`
- [X] T060 [P] Conferir `backend/src/test/java/br/com/amigosecreto/integration/OpenApiContractIT.java` e a OpenAPI gerada (`OpenApiConfig`) contra [contracts/openapi.yaml](./contracts/openapi.yaml): as três rotas, os códigos `202/204/400/403/422/429` e o tipo `reset-link-invalid`; ajustar o teste se ele enumerar rotas
- [X] T061 Rodar todos os gates como o CI: `mvn -B verify` (testes, JaCoCo ≥ 80%, Spotless) e, no frontend, `npm run lint && npm run format:check && npx tsc -b && npm run test:coverage && npm run build`; corrigir o que falhar
- [X] T062 Build das imagens Docker (backend e frontend) e `docker compose --profile mail-dev up -d --build` no WSL; conferir que sobe **também sem** `MAIL_*` (modo log) e que o backend continua `read_only` e saudável
- [X] T063 Executar o roteiro manual de [quickstart.md](./quickstart.md) (passos 1–17, com Mailpit, a 360px e a 1280px) e registrar o resultado; o passo de produção (conta SMTP real) fica **pendente do operador** — **Conferido (2026-12-08):** fluxo por HTTP e pela interface com Mailpit, telas a 360px (sem rolagem horizontal) e a 1280px; achado e corrigido o 403 do CSRF na abertura direta do link. Pendente só o envio por SMTP real em produção (operador).
- [X] T064 Revisão de segurança final: nenhum segredo versionado (`.env.example` só com chaves vazias/exemplo), `grep` por `token`, `password` e `email` em chamadas de log, o fragmento do token apagado do endereço, CSP e `nginx.conf` **inalterados**, resposta do pedido idêntica nos três casos, e a nova dependência sem alerta no SCA/Trivy do CI

---

## Dependencies & Execution Order

### Phase Dependencies

- **Setup (Phase 1)**: sem dependências; T001 primeiro, depois a emenda da constituição (T002, **antes de T019**) e T003 a T005 (T004 e T005 em paralelo)
- **Foundational (Phase 2)**: depende do Setup; **bloqueia todas as histórias**
- **US1 (Phase 3)** e **US2 (Phase 4)**: dependem da Foundational; US2 aproveita o pedido da US1 nos testes de integração (para gerar um link), mas o código de `check`/`confirm` não depende do código do pedido — com um pedido semeado direto no repositório, as duas poderiam andar em paralelo
- **US3 (Phase 5)**: depende de US1 e US2 (acrescenta limites ao pedido e ao `check`/`confirm`, e o aviso ao `confirm`)
- **Polish (Phase 6)**: depende das histórias desejadas

### User Story Dependencies

- **US1 (P1)**: depende só da Foundational
- **US2 (P1)**: depende da Foundational; testes de integração usam o fluxo de pedido da US1
- **US3 (P2)**: depende de US1 e US2

### Within Each Phase

- Testes primeiro, vendo-os falhar, depois a implementação
- Backend: entidade/DTO → tratador/serviço → controller; Frontend: api e schema → página → rota
- Tarefas que editam o **mesmo arquivo** não rodam em paralelo (`PasswordResetService.java`: T029 → T044 → T054 → T055 → T056; `PasswordResetController.java`: T029 → T045; `LoginPage.tsx`: T033 → T049; `App.tsx`: T033 → T049; `schemas.ts`: T031 → T047)

### Parallel Opportunities

- Phase 2: T006–T012 (testes) todos em paralelo; depois T013, T015, T016, T018 e T020 em paralelo, T014/T017/T019 em seguida
- US1: T021–T026 (testes) em paralelo; T030 e T031 em paralelo; T034 em paralelo com o frontend
- US2: T035–T041 (testes) em paralelo; T042, T043, T046 e T047 em paralelo
- US3: T050–T053 (testes) em paralelo; T057 em paralelo com T054–T056
- Polish: T058, T059 e T060 em paralelo

### Parallel Example: User Story 1

```text
# Testes juntos (arquivos diferentes):
T021 PasswordResetRequestHandlerTest      T024 ForgotPasswordPage.test.tsx
T022 PasswordResetControllerWebTest       T025 LoginPage/RegisterPage tests
T023 PasswordResetRequestFlowIT           T026 schemas.test.ts

# Depois, frente a frente:
Backend:  T027 → T028 → T029
Frontend: T030 + T031 → T032 → T033
Infra:    T034
```

---

## Implementation Strategy

### MVP First (US1 + US2)

1. Setup → Foundational (migração, token, mailer, limites base, rotas públicas)
2. US1: pedir o link; validar com o Mailpit
3. US2: trocar a senha; **parar e validar** o fluxo completo — é o menor conjunto utilizável (a
   spec marca as duas como P1)
4. Subir para revisão **só depois** da US3 se for aceitável expor o recurso sem limites: o MVP sem a US3
   permite enviar e-mails em massa a qualquer endereço, então a recomendação é **não publicar antes
   do T054–T056**

### Incremental Delivery

1. Setup + Foundational → base pronta
2. US1 → pedido e e-mail (demonstrável com o Mailpit)
3. US2 → recuperação completa (**MVP**)
4. US3 → limites, aviso por e-mail e limpeza (pronto para produção)
5. Polish → emenda da constituição, documentação, gates e roteiro manual

### Entrega

Branch `006-recuperacao-senha`, **uma PR** com a feature e a emenda da constituição (Constituição,
Fluxo de Desenvolvimento): merge só com os gates verdes e a aprovação no ambiente `aprovacao-manual`.
O envio em produção depende de o operador criar a conta SMTP e preencher o `.env` do servidor
(research R64).

## Notes

- [P] = arquivos diferentes, sem dependências; [Story] mapeia a tarefa à história
- Cada história deve ser completável e testável de forma independente
- Confirmar que os testes falham antes de implementar; commitar por tarefa ou grupo lógico
  (Conventional Commits: `feat(006): …`, `test(006): …`)
- Evitar: tarefas vagas, mudanças no mesmo arquivo em paralelo, dependências entre histórias que quebrem a independência
