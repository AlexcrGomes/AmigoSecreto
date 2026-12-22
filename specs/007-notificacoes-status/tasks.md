---

description: "Lista de tarefas da feature 007 — notificações de mudança de status"
---

# Tasks: Notificações de mudança de status do grupo

**Input**: Design documents from `/specs/007-notificacoes-status/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/](./contracts/), [quickstart.md](./quickstart.md)

**Tests**: **OBRIGATÓRIOS** (Constituição IV). Em cada fase, os testes vêm antes e MUST falhar antes do
código existir. Cobertura mínima de 80% de linhas.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: pode rodar em paralelo (arquivos diferentes, sem dependência de tarefa incompleta)
- **[Story]**: história da tarefa (US1, US2, US3)

## Path Conventions

- `main/` = `backend/src/main/java/br/com/amigosecreto/`; `test/` = `backend/src/test/java/br/com/amigosecreto/`
- `web/` = `frontend/src/`; testes do frontend ao lado do código
- Docker roda no WSL; comandos em "Como rodar os testes" do `README.md`

## Regras transversais (valem para todas as tarefas)

- **Sigilo** (FR-007): `notification` nunca importa `draw`; nenhum aviso traz pares, quem saiu ou desejos.
- **Logs** (FR-018): só IDs e a classe da exceção; nunca e-mail, endereço de aparelho, chaves ou conteúdo.
- **Envio fora da transação** da mudança; falha de envio nunca chega a quem sorteou (FR-005).
- **Conta sempre da sessão**; endereço de aparelho só no corpo, nunca na URL (FR-017, R82).
- Datas em UTC pelo `Clock` injetado. Única dependência nova: a de R79.
- O app MUST subir sem `MAIL_HOST` e sem `VAPID_*`.
- Telas: 360 px, alvos de 44 px, AA, pt-BR, componentes `ui/*`, tokens de cor, corte em 768 px.

---

## Phase 1: Setup

- [ ] T001 Confirmar a base verde em container (`mvn -B verify` em `backend/`; lint, format, testes com cobertura e build em `frontend/`) antes de mudar código
- [ ] T002 Criar `backend/src/main/resources/db/migration/V10__status_notifications.sql` conforme `data-model.md`: `app_user.status_email_enabled boolean NOT NULL DEFAULT true`; `push_device` com `endpoint varchar(2048) NOT NULL`, `endpoint_hash varchar(64) NOT NULL UNIQUE`, `p256dh varchar(100) NOT NULL`, `auth varchar(32) NOT NULL`, `user_id` com `ON DELETE CASCADE` e índice `(user_id, created_at)`; `status_notice` com `type` em `DRAWN|DRAW_UNDONE|FINISHED`, `status` em `PENDING|SENDING|SENT|SKIPPED|FAILED`, `attempts smallint NOT NULL DEFAULT 0` entre 0 e 3, `next_attempt_at NOT NULL`, `claimed_at` preenchido somente em `SENDING` (CHECK), FKs com `ON DELETE CASCADE`, índice parcial em `next_attempt_at` onde `PENDING` e índice em `created_at`

---

## Phase 2: Foundational

**Purpose**: e-mail compartilhado e fila de avisos. Bloqueia todas as histórias.

### Tests

- [ ] T003 [P] Criar `test/integration/MigrationV10IT.java` (padrão de `MigrationV9IT`): contas existentes ficam com `status_email_enabled = true`; valores fora das listas, `attempts` 4, `SENDING` sem `claimed_at` e `endpoint_hash` repetido são recusados; apagar conta ou grupo apaga as linhas
- [ ] T004 [P] Criar `test/mail/MailMessageSenderTest.java`: remetente, destinatário, assunto e texto UTF-8; quebras de linha não injetam cabeçalho; sem host, `available()` é falso e nada é enviado; com host e sem `MAIL_FROM`, falha na subida
- [ ] T005 [P] Criar `test/notification/StatusNoticeRecorderTest.java`: `DRAWN` e `DRAW_UNDONE` geram uma linha por conta, menos o organizador; `FINISHED` inclui o organizador; dependentes não geram linha, e o responsável recebe só uma (FR-001 a FR-004)
- [ ] T006 [P] Criar `test/notification/StatusNoticeTest.java`: transições do `data-model.md`; novas tentativas em 30 s e 2 min; a terceira falha, 24 h de idade ou 10 min em `SENDING` viram `FAILED`; reserva vencida nunca volta a `PENDING`

### Implementation

- [ ] T007 Extrair `main/mail/{MailConfig,MailProperties,MailMessageSender}.java` de `main/passwordreset/PasswordResetMailConfig.java` e adaptar `SmtpPasswordResetMailer` e `LoggingPasswordResetMailer`, sem mudar textos nem comportamento; os testes da 006 continuam passando, com ajuste só de construção (R85)
- [ ] T008 [P] Adicionar `statusEmailEnabled` a `main/auth/AppUser.java`, com método para alterar que recusa dependentes, e testes em `test/auth/AppUserTest.java`
- [ ] T009 Criar `main/notification/{StatusNotice,StatusNoticeType,StatusNoticeStatus,StatusNoticeRepository}.java`, com a reserva em lote por `FOR UPDATE SKIP LOCKED`
- [ ] T010 Criar `main/notification/StatusNoticeRecorder.java`: `@TransactionalEventListener(BEFORE_COMMIT)` para `GroupDrawnEvent`, `DrawUndoneEvent` e `GroupFinishedEvent`; publica o sinal que acorda o entregador após o commit (R77). Consulta de contas do grupo em `main/group/GroupMemberRepository.java`

**Checkpoint**: mudanças de status gravam avisos; nada é enviado ainda.

---

## Phase 3: User Story 1 - Avisos por e-mail (Priority: P1) 🎯 MVP

**Goal**: cada participante com conta recebe um e-mail quando o status muda, e pode desligá-lo.

**Independent Test**: passos 1, 2, 5 e 7 do `quickstart.md`, sem chaves VAPID.

### Tests

- [ ] T011 [P] [US1] Criar `test/notification/StatusNoticeContentTest.java`: assuntos e textos exatos de `contracts/notifications.md`, atalho e rodapé com `/avisos`; nome do grupo só no corpo, em uma linha; nenhuma classe de `main/notification` importa `br.com.amigosecreto.draw`
- [ ] T012 [P] [US1] Criar `test/notification/StatusNoticeDispatcherTest.java`: envia com e-mail ligado; `SKIPPED` se desligado ou sem SMTP; falha temporária volta à fila e definitiva vira `FAILED`; a falha de um não impede os outros; no máximo 4 envios simultâneos; logs sem e-mail nem conteúdo
- [ ] T013 [P] [US1] Criar `test/web/NotificationControllerWebTest.java`: `GET` e `PUT /notifications/settings` conforme `contracts/openapi.yaml`; `401` sem sessão, `403` sem CSRF, `400` sem o campo
- [ ] T014 [US1] Criar `test/integration/StatusEmailFlowIT.java` com um remetente que grava as mensagens: sorteio, saída aprovada e finalização avisam as pessoas certas uma vez; rollback não deixa avisos; sorteio conclui com o SMTP falhando; dois entregadores simultâneos não duplicam; desligar os e-mails não afeta a recuperação de senha; quem saiu não recebe avisos posteriores
- [ ] T015 [P] [US1] Incluir o contrato 007 em `test/integration/OpenApiContractIT.java`, ignorando `/notifications/devices*` até a T027
- [ ] T016 [P] [US1] Criar `web/pages/NotificationsPage.test.tsx`: chave de e-mail carrega, salva e desfaz em erro; seção oculta se `emailAvailable` é falso. Atualizar `web/components/AppHeader.test.tsx` e `AppNavigation.test.tsx` com o atalho "Avisos"

### Implementation

- [ ] T017 [P] [US1] Criar `main/notification/{StatusNoticeContent,StatusNoticeMailer}.java` (R80)
- [ ] T018 [US1] Criar `main/notification/StatusNoticeDispatcher.java`: acordado por `@Async` após o commit e por `@Scheduled` a cada 15 s; reserva, envia sem transação, grava o resultado e encerra reservas vencidas (R77)
- [ ] T019 [P] [US1] Criar `main/notification/StatusNoticePurger.java`, que apaga diariamente avisos encerrados há mais de 7 dias, com teste em `test/notification/StatusNoticePurgerTest.java` (R89)
- [ ] T020 [US1] Criar `main/notification/{NotificationController,NotificationSettingsService}.java` e `dto/` com `GET` e `PUT /settings`; `pushPublicKey` nula por enquanto
- [ ] T021 [US1] Criar `web/api/notifications.ts` e `web/pages/NotificationsPage.tsx` (seção "Por e-mail"); rota `/avisos` em `web/App.tsx`; sino em `web/components/AppHeader.tsx`, item em `AppNavigation.tsx` e ícone em `web/components/ui/icons.tsx`, sem nova aba na barra de baixo (R88)

**Checkpoint**: MVP publicável — PR da US1.

---

## Phase 4: User Story 2 - Notificação como app (Priority: P2)

**Goal**: instalar o app, ativar as notificações e recebê-las com ele fechado, no lugar do e-mail.

**Independent Test**: passos 3, 4, 6 e 8 do `quickstart.md`.

### Tests

- [ ] T022 [US2] Adicionar `com.zerodeplibs:zerodep-web-push-java` 2.1.5 em `backend/pom.xml` e criar `test/notification/push/WebPushEncryptionTest.java`, que decifra com o JDK 25 uma mensagem gerada pela biblioteca e confere a assinatura VAPID. **Se falhar, parar e usar a alternativa de R79**
- [ ] T023 [P] [US2] Criar `test/notification/push/PushEndpointPolicyTest.java`: aceita os quatro serviços de R82; recusa `http`, outra porta, usuário na URL, IP, `localhost`, domínio parecido (`fcm.googleapis.com.evil.com`), mais de 2048 caracteres, ponto fora da curva P-256 e `auth` diferente de 16 bytes
- [ ] T024 [P] [US2] Criar `test/notification/push/PushConfigTest.java`: sem chaves, push desligado; só uma, inválida ou par trocado, falha na subida sem mostrar o valor (R84)
- [ ] T025 [P] [US2] Criar `test/notification/push/WebPushSenderTest.java` com servidor HTTP local: `201` aceito; `404` e `410` removem o aparelho; `429`, `5xx` e tempo esgotado são temporários; redirecionamento não é seguido; validade de 24 h
- [ ] T026 [P] [US2] Ampliar `test/notification/StatusNoticeDispatcherTest.java`: um aparelho aceito dispensa o e-mail; todos falhando, vai e-mail; sem e-mail, falha temporária volta à fila; vários aparelhos recebem (FR-009, FR-010)
- [ ] T027 [P] [US2] Criar `test/integration/PushDeviceFlowIT.java`: ativar, repetir, conferir e remover; aparelho muda de conta; uma conta não confere nem remove o de outra; o 11º substitui o mais antigo; troca de senha apaga todos; `409` sem VAPID; `429` no limite. Retirar a exceção da T015
- [ ] T028 [P] [US2] Criar `web/lib/push.test.ts` e `web/hooks/usePushDevice.test.tsx`: permissão só após o toque; falha no servidor cancela a inscrição; aparelho de outra conta é cancelado ao abrir. Em `web/auth/AuthProvider.test.tsx` (criar se não existir): o logout cancela, avisa e sai, nesta ordem, mesmo com falhas
- [ ] T029 [P] [US2] Criar `web/lib/serviceWorker.test.ts`, que executa `frontend/public/sw.js` com `self` simulado: mostra o aviso com `tag`; conteúdo inválido mostra o texto genérico; o toque foca ou abre a janela e recusa endereço externo

### Implementation

- [ ] T030 [P] [US2] Criar `main/notification/push/{PushConfig,PushProperties,PushEndpointPolicy}.java` e `app.push.*` em `backend/src/main/resources/application.yml`
- [ ] T031 [P] [US2] Criar `main/notification/push/{PushDevice,PushDeviceRepository}.java`; `toString` só com o `id`
- [ ] T032 [US2] Criar `main/notification/push/{PushSender,WebPushSender}.java` com o `HttpClient` do JDK, tempo limite de 10 s e sem redirecionamento
- [ ] T033 [US2] Criar `main/notification/push/PushDeviceService.java`, as três rotas de aparelho em `main/notification/NotificationController.java`, `pushPublicKey` nas configurações e a política de registro em `main/ratelimit/` (10 por hora por conta)
- [ ] T034 [US2] Escolher o canal em `main/notification/StatusNoticeDispatcher.java` (R81)
- [ ] T035 [US2] Apagar os aparelhos da conta em `main/passwordreset/PasswordResetService.java`, na transação da troca (FR-013)
- [ ] T036 [P] [US2] Criar `frontend/public/manifest.webmanifest` (`id` e `start_url` `/`, `display` `standalone`, pt-BR, cores da 005), os ícones de 192, 512, 512 *maskable* e 180 px em `frontend/public/icons/` a partir da marca atual, e as referências em `frontend/index.html`
- [ ] T037 [P] [US2] Criar `frontend/public/sw.js` só com `push` e `notificationclick`, sem cache (R87), e incluí-lo no lint em `frontend/eslint.config.js`
- [ ] T038 [P] [US2] Ajustar `frontend/nginx.conf`: tipo `application/manifest+json` para o manifesto e `no-cache` para `sw.js`, mantendo os cabeçalhos de segurança em ambos e a CSP atual
- [ ] T039 [US2] Criar `web/lib/push.ts` e `web/hooks/{usePushDevice,useInstallPrompt}.ts`; registrar o service worker em `web/main.tsx`; ajustar o logout em `web/auth/AuthProvider.tsx` (R83)
- [ ] T040 [US2] Adicionar "Neste aparelho" a `web/pages/NotificationsPage.tsx`, com testes: ativar, estado ativo, "Instalar o app", passo a passo do iPhone, navegador sem suporte e servidor sem push
- [ ] T041 [P] [US2] Repassar `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY` e `VAPID_SUBJECT` em `compose.yaml` e documentá-las em `.env.example` e `docs/deploy.md`, com o comando de geração

**Checkpoint**: PR da US2. O roteiro em aparelhos reais depende da publicação em HTTPS.

---

## Phase 5: User Story 3 - Controlar os avisos (Priority: P3)

**Goal**: ver e controlar todos os avisos, e descobrir o recurso pela tela inicial.

**Independent Test**: desativar em um aparelho mantém os outros; permissão bloqueada é explicada; o convite dispensado não volta.

### Tests

- [ ] T042 [P] [US3] Ampliar `web/pages/NotificationsPage.test.tsx`: "Desativar neste aparelho" e permissão bloqueada
- [ ] T043 [P] [US3] Criar `web/components/NotificationInvite.test.tsx`: aparece se dá para ativar ou é iPhone sem instalar; some se ativo, bloqueado, sem suporte ou dispensado; funciona com `localStorage` indisponível

### Implementation

- [ ] T044 [US3] Completar os estados em `web/pages/NotificationsPage.tsx` conforme `contracts/ui-routes.md`
- [ ] T045 [US3] Criar `web/components/NotificationInvite.tsx` e usá-lo em `web/pages/HomePage.tsx`

**Checkpoint**: três histórias completas — PR da US3, junto com a fase 6.

---

## Phase 6: Polish

- [ ] T046 [P] Ampliar `test/integration/SecrecyIT.java`: e-mails e notificações de um sorteio, inclusive para responsável de dependente, não contêm os nomes sorteados; os logs não têm endereço, chave, e-mail nem conteúdo
- [ ] T047 [P] Criar `test/integration/StatusNoticePerformanceIT.java`: 100 contas, com atraso de 200 ms por envio simulado, avisadas em menos de 1 min (SC-001)
- [ ] T048 [P] Atualizar `README.md` e `CONTRIBUTING.md` (regras da feature 007: sigilo, lista de serviços permitidos, service worker sem cache)
- [ ] T049 Executar o `quickstart.md` no navegador integrado, a 360 e 1280 px, com Mailpit, e registrar o resultado no próprio arquivo
- [ ] T050 Validar em Android e iPhone reais, no ambiente publicado (**depende do mantenedor**: chaves VAPID e SMTP no `.env` do servidor), e registrar em `quickstart.md`
- [ ] T051 Rodar todos os gates do CI e conferir os Princípios I a VIII no PR final

---

## Dependencies & Execution Order

- Setup → Foundational → US1 → US2 → US3 → Polish. A US2 amplia o entregador e a página da US1; a US3 completa as telas da US2.
- Fundação: T007 antes do e-mail da US1; T009 antes de T010.
- US1: T017 → T018; T020 → T021.
- US2: **T022 primeiro**, pois decide a biblioteca; T030 e T031 → T032 e T033 → T034 e T035; T036 e T037 → T039 → T040.

## Parallel Example

```text
Fundação: T003, T004, T005, T006
US1:      T011, T012, T013, T016
US2:      T023, T024, T025, T028, T029 · depois T036, T037, T038, T041
US3:      T042, T043
```

## Implementation Strategy

1. **MVP**: fases 1 a 3. Todos já são avisados por e-mail; depende só do SMTP em produção.
2. **US2**: app e notificações; sem chaves VAPID, publicar não muda nada para os usuários.
3. **US3 e acabamento**. Pausa para revisão ao fim de cada PR.
