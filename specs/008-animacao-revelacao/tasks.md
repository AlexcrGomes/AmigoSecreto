---

description: "Lista de tarefas da feature 008 — animação divertida ao revelar o amigo secreto"
---

# Tasks: Animação divertida ao revelar o amigo secreto

**Input**: Design documents from `/specs/008-animacao-revelacao/`

**Prerequisites**: [plan.md](./plan.md), [spec.md](./spec.md), [research.md](./research.md),
[data-model.md](./data-model.md), [contracts/ui-reveal.md](./contracts/ui-reveal.md),
[quickstart.md](./quickstart.md)

**Tests**: **OBRIGATÓRIOS** (Constituição IV). Em cada fase, os testes vêm antes e MUST falhar antes do
código existir. Cobertura mínima de 80% de linhas.

## Format: `[ID] [P?] [Story] Description`

- **[P]**: pode rodar em paralelo (arquivos diferentes, sem dependência de tarefa incompleta)
- **[Story]**: história da tarefa (US1, US2, US3)

## Path Conventions

- `web/` = `frontend/src/`; testes ao lado do código
- Node 24, como no `frontend/Dockerfile`; contêiner pelo Docker do WSL se a versão local divergir

## Regras transversais (valem para todas as tarefas)

- **Sigilo** (FR-007 a FR-009): o nome não entra na página em `hidden` nem em `suspense`; `useReveal` não
  recebe nome; nenhum `console.*` nem gravação no aparelho.
- **Fases por temporizador**, nunca por `animationend` (FR-015, R92); classes de animação só em `suspense` e
  `opening`.
- Só `transform` e `opacity` animados; nenhum estilo embutido no HTML (CSP); cores pelos tokens da 005.
- Nenhuma dependência nova; Glisse só em `components/ui/*`; textos em pt-BR.

---

## Phase 1: Setup

- [ ] T001 Instalar dependências com `npm ci` em `frontend/` e confirmar a base verde (lint, `format:check`, testes com cobertura e build) antes de mudar código

---

## Phase 2: Foundational

**Purpose**: fases da revelação e botão ocupado sem perder o foco. Bloqueia todas as histórias.

### Tests

- [ ] T002 [P] Criar `web/hooks/useReveal.test.tsx` com relógio falso: `hidden → suspense → opening → shown`; suspense mínimo de 900 ms com resultado imediato; resultado atrasado abre ao chegar, sem nova espera; `opening` dura 1.800 ms; ocultar em qualquer fase volta a `hidden` e limpa os temporizadores; desmontar limpa os temporizadores; resultado que muda em `shown` não reinicia; com "reduzir movimento", `suspense` vai direto a `shown` quando o resultado chega, inclusive se a preferência mudar no meio; falha volta a `hidden`, e uma nova tentativa refaz o suspense
- [ ] T003 [P] Estender `web/components/ui/Button.test.tsx`: `loading` com `keepFocus` usa `aria-disabled` e `aria-busy`, não usa `disabled`, mantém o foco e não chama `onClick` (clique, Enter e espaço) nem envia formulário; `loading` sem `keepFocus` continua igual

### Implementation

- [ ] T004 Criar `web/hooks/useReveal.ts` conforme `data-model.md` e R92, sem conhecer nome nem API
- [ ] T005 Adicionar `keepFocus` a `web/components/ui/Button.tsx` (R95), com a aparência de ocupado

**Checkpoint**: fases e botão testados; nenhuma tela mudou.

---

## Phase 3: User Story 1 - Abrir o presente (Priority: P1) 🎯

**Goal**: os dois cartões mostram o presente, os confetes e o nome.

**Independent Test**: passos 1 a 4, 9 e 10 do `quickstart.md`.

### Tests

- [ ] T006 [P] [US1] Criar `web/components/group/SecretReveal.test.tsx`: `hidden` mostra `••••••` com "Nome oculto"; `suspense` mostra o presente e não tem o nome na página, mesmo recebendo-o; `opening` mostra o nome uma só vez, a tampa e 16 confetes; `shown` tem só o nome, sem classe de animação; enfeites em `aria-hidden`, sem receber toques, e iguais para nomes diferentes (FR-001, FR-004, FR-006 a FR-008)
- [ ] T007 [P] [US1] Estender `web/components/group/SecretFriendCard.test.tsx` com relógio falso: nome ausente da página até 900 ms, com a resposta já recebida; valor e lista entram junto do nome; "Ocultar" durante a abertura some com tudo e descarta a consulta; revelar de novo repete a animação; segundo clique de um duplo clique é ignorado; reconexão não refaz a busca nem a animação; nada em `localStorage`, `sessionStorage` ou `console` (FR-003, FR-005, FR-009, R97)
- [ ] T008 [P] [US1] Estender `web/components/group/DependentSecretFriendCard.test.tsx` com relógio falso: só o cartão acionado anima; o segundo cartão, com a resposta já em memória, tem o próprio suspense e não mostra o nome antes dele; dois cartões ao mesmo tempo não interferem (FR-002)
- [ ] T009 [US1] Ajustar os testes existentes dos dois cartões e de `web/pages/GroupPage.{drawn,finished,layout}.test.tsx` que revelam sem tratar de animação para usar "reduzir movimento" (R99), sem enfraquecer nenhuma verificação; trocar as asserções de `reveal-in` pelas novas

### Implementation

- [ ] T010 [US1] Criar `web/components/group/SecretReveal.tsx`: palco de altura mínima de 7rem com `overflow` cortado, presente em SVG com tampa separada, 16 confetes e nome com quebra de linha (R93, R94)
- [ ] T011 [US1] Trocar `reveal-pop` em `web/index.css` pelas animações do presente, da tampa, dos confetes e do nome, com nome legível até 400 ms após a abertura e tudo parado antes do fim de `opening` (R92, R93)
- [ ] T012 [US1] Usar `useReveal`, `SecretReveal` e `keepFocus` em `web/components/group/SecretFriendCard.tsx`; `refetchOnReconnect: false`; decidir pela fase, não por `isFetching`; ignorar o segundo clique; remover `revealedNameClasses`
- [ ] T013 [US1] Fazer o mesmo em `web/components/group/DependentSecretFriendCard.tsx`, com uma fase por cartão e a consulta compartilhada como hoje

**Checkpoint**: a animação funciona nos dois cartões.

---

## Phase 4: User Story 2 - Sem movimento, leitor de tela e teclado (Priority: P1)

**Goal**: o resultado chega a todos sem depender da animação.

**Independent Test**: passos 5 e 6 do `quickstart.md`.

### Tests

- [ ] T014 [P] [US2] Em `web/components/group/SecretReveal.test.tsx`: com "reduzir movimento", nem presente nem confetes são montados e a espera mostra o indicador atual; a região `aria-live="polite"` existe vazia antes da revelação, é o mesmo elemento depois e contém uma única vez "Seu amigo secreto é Carla" ou "Lucas tirou Carla"; "Revelando" é anunciado na espera (FR-010, FR-011, FR-013)
- [ ] T015 [P] [US2] Nos testes dos dois cartões: revelar e ocultar por Enter e espaço mantém o foco no mesmo botão, que muda de "Revelar" para "Ocultar" e volta; com "reduzir movimento", o nome aparece assim que a resposta chega (FR-010, FR-012)

### Implementation

- [ ] T016 [US2] Completar `web/components/group/SecretReveal.tsx` com a região de anúncio, o prefixo para leitor de tela e o caminho sem movimento (R94, R96), ajustando os dois cartões no que faltar para o foco

**Checkpoint**: resultado acessível nos dois cartões.

---

## Phase 5: User Story 3 - Demora e erro (Priority: P2)

**Goal**: a animação nunca prende a pessoa.

**Independent Test**: passos 7 e 8 do `quickstart.md`.

### Tests

- [ ] T017 [P] [US3] Nos testes dos dois cartões: resposta de 5 s mantém o presente e abre ao chegar; erro para a animação, mostra o alerta, mantém o nome oculto e o foco no botão; "Revelar" tenta de novo, some com o alerta anterior e refaz o suspense (FR-012 a FR-014)
- [ ] T018 [P] [US3] Em `web/pages/GroupPage.drawn.test.tsx`: `draw-undone` durante o suspense, com resposta pendente, não mostra o nome depois; sair da página no meio não deixa temporizador nem erro (R98)

### Implementation

- [ ] T019 [US3] Ajustar `web/components/group/{SecretFriendCard,DependentSecretFriendCard}.tsx` e `web/hooks/useReveal.ts` no que os testes de erro, nova tentativa e desmontagem apontarem

**Checkpoint**: as três histórias completas.

---

## Phase 6: Polish

- [ ] T020 Rodar em `frontend/` lint, `format:check`, testes com cobertura e build; cobertura ≥ 80% e `package.json` e `package-lock.json` sem mudança
- [ ] T021 Conferir no navegador os 10 passos do `quickstart.md` com API simulada e dados fictícios, e repetir o passo 1 sobre o build com a CSP do `nginx.conf`; o arquivo de simulação fica fora do repositório
- [ ] T022 Anotar em `specs/005-redesenho-visual/research.md` (R50) que a transição de até 300 ms foi substituída pela 008, e registrar no `quickstart.md` da 008 o que foi verificado e o que ficou para conferência manual

---

## Dependencies & Execution Order

- T001 → Phase 2 → US1 → US2 → US3 → Polish. US2 e US3 completam os arquivos da US1; por isso são em
  sequência e vão no mesmo PR (plano, "Entregas").
- Em cada fase, testes antes do código. T012 e T013 dependem de T010 e T011.

### Parallel Opportunities

- T002 e T003; T006, T007 e T008; T014 e T015; T017 e T018.

## Implementation Strategy

A US1 já mostra a animação e serve para uma primeira olhada no navegador, mas só se integra com a US2 e a US3
prontas. Commits por fase, em Conventional Commits. Push e PR só a pedido do usuário.
