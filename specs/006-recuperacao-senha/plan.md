# Implementation Plan: Recuperação de senha

**Branch**: `006-recuperacao-senha` | **Date**: 2026-12-08 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/006-recuperacao-senha/spec.md`

## Summary

Quem esquece a senha pede um link pelo e-mail, abre o link, define uma nova senha e volta ao
login. O link é de uso único, vale 30 minutos e só o mais recente de cada conta funciona; a troca
encerra todas as sessões da conta, libera o bloqueio de login e avisa o dono por e-mail.

Abordagem técnica:

- **Backend**: módulo novo `passwordreset` (controller → service → repository), três rotas públicas
  sob `/api/v1/auth/password-reset/*` e uma tabela nova (`password_reset_request`, migração V9). O
  token tem 256 bits de `SecureRandom` e só o **hash SHA-256** é gravado (R61). O pedido responde
  sempre `202` e faz o trabalho (consulta, token, e-mail) **depois** da resposta, num evento
  assíncrono, para que o tempo de resposta não revele quais e-mails têm conta (R63).
- **E-mail**: primeira dependência nova, `spring-boot-starter-mail` (versão do Spring Boot), por trás de
  uma interface `PasswordResetMailer`; SMTP configurado por variáveis de ambiente; texto simples em
  pt-BR; sem SMTP configurado o app sobe e só registra o aviso (R64). Em desenvolvimento, um Mailpit
  opcional no Compose (R73).
- **Segurança**: o link usa **fragmento** (`/redefinir-senha#token=…`), que nunca chega ao servidor,
  aos logs do proxy nem ao `Referer` (R62); limites de tentativa pelo `RateLimiter` existente
  (R65); troca e consumo do token na mesma transação, com bloqueio de linha para valer sob
  concorrência (R66); sessões do Spring Session apagadas pelo índice de principal (R68).
- **Frontend**: duas telas públicas (`/esqueci-senha`, `/redefinir-senha`), o atalho no login e o aviso
  de sucesso ao voltar para ele (R72). Nenhuma biblioteca nova.
- **Governança**: a lista de rotas públicas do Princípio III da constituição precisa de **emenda
  (1.3.0 → 1.4.0)**, e a regra FR-006 da feature 001 ganha uma nota de substituição (R74).

Decisões em [research.md](./research.md) (R61–R75).

## Technical Context

**Language/Version**: Java 25 + Spring Boot 4.1.2 (backend); TypeScript 6 + React 19 (frontend) — sem
mudança

**Primary Dependencies**: as de hoje + **`spring-boot-starter-mail`** (nova; versão gerenciada pelo
Spring Boot; Jakarta Mail/Angus Mail) — justificada em R64. Frontend: nenhuma nova.
Reaproveita Spring Security (`PasswordEncoder`), Spring Session JDBC, Bucket4j/Caffeine
(`RateLimiter`), Flyway, react-hook-form + zod, TanStack Query, MSW

**Storage**: PostgreSQL — tabela nova `password_reset_request` (V9); datas em UTC. O Spring Session
JDBC já existente guarda as sessões encerradas na troca

**Testing**: JUnit 5 + Mockito + AssertJ; Testcontainers com PostgreSQL real; Vitest + RTL + MSW;
captura de logs para provar que token e e-mail não vazam. Testes primeiro nas regras críticas
(token, expiração, uso único, invalidação)

**Target Platform**: containers Docker (compose) e o servidor-apps em produção, como hoje

**Project Type**: aplicação web (`backend/` + `frontend/`)

**Performance Goals**: pedido responde em ≤ 200 ms p95 (só valida, limita e publica o evento); e-mail
disparado em segundos, chegando em ≤ 1 min em 95% dos casos (SC-002); troca concluída em ≤ 1 s

**Constraints**: resposta ao pedido idêntica e de tempo constante, exista ou não a conta; nada de
token, senha ou e-mail completo em logs; a imagem do backend segue `read_only`; sem SMTP o app
continua subindo

**Scale/Scope**: dezenas de usuários; 2 telas novas, 3 endpoints, 1 tabela, 2 e-mails

## Constitution Check

*GATE: passar antes da pesquisa e reavaliar depois do design.*

| Princípio | Avaliação | Situação |
|-----------|-----------|----------|
| I. Sigilo | A feature não lê nem escreve pares, grupos ou dependentes (FR-018). Rotas públicas não devolvem dados de usuários. Teste de integração prova que a troca de senha deixa o sorteio e as participações intactos | ✅ |
| II. Sorteio | Não toca no sorteio | ✅ n/a |
| III. Segurança por padrão | Senha nova passa pelo mesmo `PasswordEncoder` (BCrypt 12); token de 256 bits com expiração; limite de tentativas; CSRF segue ativo; segredo SMTP só por variável de ambiente (e `.env.example`); nada de token no `localStorage` nem na URL enviada ao servidor. **Exige emenda**: a lista de rotas públicas ("cadastro, login, token CSRF e saúde") precisa incluir as três rotas de recuperação | ⚠️ emenda 1.4.0 (tarefa; ver Complexity Tracking) |
| IV. Testes | TDD em `PasswordResetService`, expiração, uso único e invalidação; Testcontainers para repositório, concorrência e sessões; Vitest para as telas; cobertura ≥ 80% | ✅ |
| V. Varredura | A dependência nova passa pelo SCA e pela varredura de imagem do CI; nenhum segredo versionado (Gitleaks) | ✅ |
| VI. Mobile-first | Telas em 360px, alvos de 44px, rótulos e erros claros, estados de carregamento/sucesso/erro, pt-BR, mesmo visual da 005 | ✅ |
| VII. Containerização | `docker compose up` continua funcionando sem SMTP; Mailpit só em perfil opcional, com tag fixada; configuração por variáveis | ✅ |
| VIII. Simplicidade | Um módulo em camadas, sem microsserviço; 1 dependência nova e justificada; sem biblioteca de template de e-mail nem fila; contrato OpenAPI em `/api/v1` | ✅ |

**Reavaliação depois do design (Phase 1)**: sem mudança. Os pontos de atenção continuam sendo a
emenda da constituição e o serviço SMTP a ser fornecido pelo operador.

## Project Structure

### Documentation (this feature)

```text
specs/006-recuperacao-senha/
├── plan.md              # Este arquivo
├── research.md          # Decisões R61–R75
├── data-model.md        # Tabela password_reset_request e estados
├── quickstart.md        # Como validar de ponta a ponta
├── contracts/
│   ├── openapi.yaml     # 3 rotas novas
│   └── ui-routes.md     # 2 telas novas + mudança no login
├── checklists/requirements.md
└── tasks.md             # Gerado por /speckit-tasks
```

### Source Code (repository root)

```text
backend/
├── pom.xml                                                    # + spring-boot-starter-mail
└── src/
    ├── main/
    │   ├── java/br/com/amigosecreto/
    │   │   ├── auth/AppUser.java                              # + changePassword(hash)
    │   │   ├── auth/AppUserRepository.java                    # + findByEmailForUpdate, findByIdForUpdate
    │   │   ├── passwordreset/                                 # NOVO módulo
    │   │   │   ├── PasswordResetController.java               # 3 rotas públicas
    │   │   │   ├── PasswordResetService.java                  # pedido, check, confirmação
    │   │   │   ├── PasswordResetRequested.java                # evento (e-mail normalizado)
    │   │   │   ├── PasswordResetRequestHandler.java           # @Async: busca, gera token, envia
    │   │   │   ├── PasswordResetToken.java                    # gera e calcula o hash do token
    │   │   │   ├── PasswordResetRequest.java                  # entidade
    │   │   │   ├── PasswordResetRequestRepository.java
    │   │   │   ├── PasswordResetPurger.java                   # @Scheduled: apaga pedidos antigos
    │   │   │   ├── SessionTerminator.java                     # encerra sessões da conta
    │   │   │   ├── PasswordResetMailer.java                   # interface
    │   │   │   ├── SmtpPasswordResetMailer.java               # JavaMailSender
    │   │   │   ├── LoggingPasswordResetMailer.java            # sem SMTP: só avisa no log
    │   │   │   └── dto/{ForgotPasswordRequest,CheckResetTokenRequest,ResetPasswordRequest}.java
    │   │   ├── ratelimit/                                     # + 3 políticas e resetByKeyPrefix
    │   │   ├── config/SecurityConfig.java                     # + 3 rotas públicas
    │   │   └── config/AsyncConfig.java                        # @EnableAsync (executor virtual)
    │   └── resources/
    │       ├── application.yml                                # app.mail.*, app.public-base-url, limites
    │       └── db/migration/V9__password_reset.sql
    └── test/java/br/com/amigosecreto/passwordreset/           # unitários + integração (Testcontainers)

frontend/src/
├── api/auth.ts                                                # + 3 chamadas
├── lib/schemas.ts                                             # + forgotPasswordSchema, resetPasswordSchema
├── pages/ForgotPasswordPage.tsx (+ .test.tsx)                 # NOVO
├── pages/ResetPasswordPage.tsx (+ .test.tsx)                  # NOVO
├── pages/LoginPage.tsx (+ .test.tsx)                          # atalho e aviso de sucesso
└── App.tsx                                                    # 2 rotas públicas

compose.yaml · .env.example · docs/deploy.md                   # variáveis MAIL_* e APP_PUBLIC_URL; Mailpit opcional
.specify/memory/constitution.md                                # emenda 1.4.0 (rotas públicas)
specs/001-amigo-secreto-sorteio/spec.md                        # nota "Alterado pela feature 006" no FR-006
```

**Structure Decision**: mesmo monorepo e mesma divisão em camadas das features anteriores. O módulo
`passwordreset` fica separado de `auth` porque tem ciclo de vida, tabela e e-mails próprios, e só
toca em `auth` por `AppUserRepository` e pelo novo `AppUser.changePassword`.

## Complexity Tracking

| Violação / desvio | Por que é necessário | Alternativa mais simples recusada porque |
|-------------------|----------------------|-------------------------------------------|
| Emenda da constituição (Princípio III, rotas públicas), versão 1.4.0 | A recuperação só funciona sem login; a lista atual de rotas públicas proíbe qualquer outra | Exigir login na recuperação é contraditório; deixar a constituição desatualizada violaria a regra de governança. A emenda é MINOR (orientação ampliada) e vai numa tarefa, via `/speckit-constitution`, no mesmo PR |
| Dependência nova `spring-boot-starter-mail` | Enviar o link por e-mail é o núcleo da feature; a política de dependências do projeto só admite novas por necessidade de funcionalidade | Chamar um serviço HTTP de e-mail (Resend, SendGrid…) prenderia o projeto a um fornecedor e exigiria cliente HTTP próprio; SMTP é o padrão aberto e a biblioteca é a do próprio Spring Boot, sem versão a administrar |
| Processamento assíncrono do pedido (`@Async`) | Garante tempo de resposta igual para e-mail com e sem conta (FR-003/SC-003) e não prende a requisição ao SMTP | Fazer tudo na requisição deixaria o tempo diferente (uma consulta + gravação + envio só para quem tem conta); equalizar com `sleep` é frágil |
