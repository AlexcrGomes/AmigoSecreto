# Implementation Plan: Notificações de mudança de status do grupo

**Branch**: `007-notificacoes-status` | **Date**: 2026-12-22 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/007-notificacoes-status/spec.md`

## Summary

Quando um grupo é sorteado, tem o sorteio desfeito ou é finalizado, os participantes com conta são avisados:
por notificação nos aparelhos em que a ativaram ou, sem nenhum, por e-mail.

- **Backend**: módulo novo `notification`. A mudança de status grava os avisos na mesma transação, e um
  entregador os envia depois (R77), escolhendo o canal na hora (R81). Os eventos atuais não mudam (R76).
- **Aparelho**: o frontend vira um app instalável, com Web Push padrão (R78). Uma dependência nova no
  backend, sem dependências próprias (R79); nenhuma no frontend (R87).
- **E-mail**: o SMTP da 006 passa a ser compartilhado (R85).
- **Telas**: página `/avisos`, atalho e cartão de convite (R88).

Decisões em [research.md](./research.md) (R76–R90).

## Technical Context

**Language/Version**: Java 25 + Spring Boot 4.1.2; TypeScript 6 + React 19 — sem mudança

**Primary Dependencies**: as de hoje + `com.zerodeplibs:zerodep-web-push-java` 2.1.5 (R79)

**Storage**: PostgreSQL — `push_device`, `status_notice` e uma coluna em `app_user` (V10)

**Testing**: JUnit 5, Mockito, AssertJ, Testcontainers; Vitest, RTL, MSW; aparelhos reais no roteiro manual

**Target Platform**: Docker Compose e servidor-apps (HTTPS); navegadores com Web Push; iOS 16.4+ instalado

**Project Type**: aplicação web (`backend/` + `frontend/`)

**Performance Goals**: 95% dos avisos em até 1 min (SC-001), com até 100 pessoas por grupo; a gravação na fila
não altera de forma perceptível o tempo do sorteio

**Constraints**: sem pares nem dados pessoais em avisos e logs; envio nunca dentro da transação da mudança;
servidor de 2 GB compartilhado; o app sobe sem SMTP e sem chaves VAPID

**Scale/Scope**: dezenas de usuários; 1 tela, 5 operações de API, 2 tabelas

## Constitution Check

| Princípio | Avaliação | Situação |
|-----------|-----------|----------|
| I. Sigilo | Aviso feito só de tipo, nome e ID do grupo; o módulo não acessa os pares (testado); conteúdo cifrado até o aparelho | ✅ |
| II. Sorteio | Algoritmo intocado; a única escrita a mais é a fila, na mesma transação; falha de envio não o afeta | ✅ |
| III. Segurança | Nenhuma rota pública nova; conta sempre da sessão; endereço do aparelho em lista permitida (SSRF); chave VAPID por variável; `localStorage` só com o marcador de convite dispensado | ✅ |
| IV. Testes | TDD em destinatários, canal, conteúdo e validação; PostgreSQL real; cobertura ≥ 80% | ✅ |
| V. Varredura | Dependência nova passa pelo SCA do CI | ✅ |
| VI. Mobile-first | Página a 360 px; sem quinta aba; todos os estados descritos | ✅ |
| VII. Containers | `docker compose up` funciona sem configuração nova; nenhum serviço novo | ✅ |
| VIII. Simplicidade | Fila em tabela, sem broker; service worker sem cache nem biblioteca | ✅ |

**Reavaliação depois do design**: sem mudança; nenhuma emenda necessária.

## Project Structure

### Documentation (this feature)

```text
specs/007-notificacoes-status/
├── plan.md · research.md · data-model.md · quickstart.md
├── contracts/{openapi.yaml, notifications.md, ui-routes.md}
├── checklists/requirements.md
└── tasks.md             # Gerado por /speckit-tasks
```

### Source Code (repository root)

```text
backend/
├── pom.xml                                  # + zerodep-web-push-java
└── src/main/
    ├── java/br/com/amigosecreto/
    │   ├── mail/                            # NOVO: MailConfig, MailProperties, MailMessageSender (extraídos da 006)
    │   ├── notification/                    # NOVO
    │   │   ├── NotificationController, NotificationSettingsService
    │   │   ├── StatusNotice(+Repository), StatusNoticeRecorder   # grava antes do commit
    │   │   ├── StatusNoticeDispatcher, StatusNoticePurger        # envia e limpa
    │   │   ├── StatusNoticeContent, StatusNoticeMailer
    │   │   ├── dto/
    │   │   └── push/                        # PushDevice(+Repository), PushDeviceService,
    │   │                                    # PushEndpointPolicy, PushSender, WebPushSender, PushConfig
    │   ├── passwordreset/                   # usa mail/ e apaga aparelhos na troca de senha
    │   ├── auth/AppUser.java                # + statusEmailEnabled
    │   └── ratelimit/                       # + política de registro de aparelho
    └── resources/{application.yml, db/migration/V10__status_notifications.sql}

frontend/
├── index.html · nginx.conf                  # manifesto, ícone da Apple, tipo e cache do sw.js
├── public/{manifest.webmanifest, sw.js, icons/}
└── src/
    ├── api/notifications.ts
    ├── lib/push.ts · hooks/usePushDevice.ts · hooks/useInstallPrompt.ts
    ├── pages/NotificationsPage.tsx
    ├── components/NotificationInvite.tsx
    └── components/{AppHeader,AppNavigation}.tsx, auth/AuthProvider.tsx, pages/HomePage.tsx, App.tsx

compose.yaml · .env.example · docs/deploy.md · CONTRIBUTING.md · README.md
```

**Structure Decision**: mesmo monorepo e mesmas camadas. `notification` só escuta eventos e lê grupo, membros
e conta; nenhum módulo de grupo ou sorteio passa a depender dele.

## Entregas

Um PR por história: **US1** (fila, e-mail compartilhado e avisos por e-mail), **US2** (app instalável e
notificações) e **US3** (preferências e acabamento). O rodapé do e-mail aponta para `/avisos`, então a chave
de e-mail e uma página mínima entram já na US1; a US3 completa os estados.

## Complexity Tracking

| Desvio | Por que é necessário | Alternativa mais simples recusada porque |
|--------|----------------------|------------------------------------------|
| Dependência `zerodep-web-push-java` | Cifra e assinatura exigidas pelo Web Push | Criptografia própria é arriscada; sem conteúdo, o aviso seria genérico |
| Fila em tabela em vez de só `@Async` | Um reinício após o sorteio perderia avisos que ninguém pode repetir | `@Async` puro não cumpre a SC-002 |
