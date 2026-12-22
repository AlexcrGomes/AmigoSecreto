# Implementation Plan: Animação divertida ao revelar o amigo secreto

**Branch**: `008-animacao-revelacao` | **Date**: 2026-12-22 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/008-animacao-revelacao/spec.md`

## Summary

Ao tocar em "Revelar", um presente balança no cartão, abre com confetes e dá lugar ao nome. Só o
`frontend/` muda, sem dependência nova e sem alterar a API.

- **Tempo**: um hook controla as fases com temporizadores próprios; o CSS só desenha (R91, R92).
- **Desenho**: presente em SVG e 16 confetes em CSS, com as cores da 005 (R93).
- **Sigilo**: o nome só entra na página na fase de abertura, uma única vez (R94).
- **Acessibilidade**: região de anúncio, foco mantido no botão e caminho sem movimento (R94–R96).
- **Reuso**: os dois cartões usam o mesmo hook e o mesmo componente (R97).

Decisões em [research.md](./research.md) (R91–R99).

## Technical Context

**Language/Version**: TypeScript 6 + React 19, sem mudança

**Primary Dependencies**: as de hoje (Tailwind 4, TanStack Query, Glisse só em `components/ui/*`); nenhuma nova

**Storage**: N/A; nada é gravado no aparelho

**Testing**: Vitest, RTL e MSW, com relógio falso para as fases; navegador para movimento e larguras

**Target Platform**: navegadores atuais em celular, tablet e computador

**Project Type**: aplicação web (somente `frontend/`)

**Performance Goals**: nome legível em até 2 s e fim em até 4 s (SC-001); só `transform` e `opacity` animados

**Constraints**: CSP com `style-src 'self'`; sem rolagem horizontal em 360, 768 e 1280 px; nome fora da página
até a abertura

**Scale/Scope**: 2 cartões, 1 hook, 1 componente e um bloco de CSS

## Constitution Check

| Princípio | Avaliação | Situação |
|-----------|-----------|----------|
| I. Sigilo | Nome só entra na página na abertura; enfeites iguais para todos; sem log nem armazenamento; testes antes do código | ✅ |
| II. Sorteio | Não tocado | ✅ |
| III. Segurança | Sem rota nova; sem estilo ou script embutido no HTML (CSP) | ✅ |
| IV. Testes | TDD nas fases, sigilo, erro e acessibilidade; cobertura ≥ 80% | ✅ |
| V. Varredura | Sem dependência nova | ✅ |
| VI. Mobile-first | Desenhado a 360 px; botão de 44 px; carregamento, sucesso e erro mantidos | ✅ |
| VII. Containers | Sem mudança | ✅ |
| VIII. Simplicidade | CSS e React; um hook e um componente compartilhados | ✅ |

`@keyframes` e os confetes são CSS próprio porque o Tailwind não os oferece prontos (permitido pelo VI).

**Reavaliação depois do design**: sem mudança; nenhuma emenda necessária.

## Project Structure

### Documentation (this feature)

```text
specs/008-animacao-revelacao/
├── plan.md · research.md · data-model.md · quickstart.md
├── contracts/ui-reveal.md
├── checklists/requirements.md
└── tasks.md             # Gerado por /speckit-tasks
```

### Source Code (repository root)

```text
frontend/src/
├── hooks/useReveal.ts                         # NOVO: fases e temporizadores (+ teste)
├── components/group/SecretReveal.tsx          # NOVO: presente, confetes, nome e anúncio (+ teste)
├── components/group/SecretFriendCard.tsx      # usa os dois
├── components/group/DependentSecretFriendCard.tsx
├── components/ui/Button.tsx                   # "ocupado" sem perder o foco (+ teste)
├── index.css                                  # animações no lugar de reveal-pop
└── pages/GroupPage.*.test.tsx                 # ajustes de espera, se preciso
```

**Structure Decision**: a animação é da tela do grupo, então fica em `components/group`; o hook não conhece
nomes nem a API.

## Entregas

**Um PR só**, com as três histórias. É uma exceção à regra de um PR por história: a US1 sem a US2 e a US3
poria na `main` uma animação que ignora "reduzir movimento" ou prende a tela no erro. Os commits seguem as
histórias.

A 007 também está aberta, mas não toca nestes arquivos do código; não há ordem obrigatória entre os PRs.

## Complexity Tracking

Nenhuma violação da constituição.
