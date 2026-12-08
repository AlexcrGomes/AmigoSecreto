# Quickstart: validar a recuperação de senha

Roteiro para provar a feature de ponta a ponta. Detalhes em [contracts/openapi.yaml](./contracts/openapi.yaml),
[contracts/ui-routes.md](./contracts/ui-routes.md) e [data-model.md](./data-model.md). Docker só
funciona pelo WSL (`wsl -e docker`).

## Pré-requisitos

- `.env` preenchido como no [README](../../README.md); para ver os e-mails sem SMTP real, use o perfil
  `mail-dev` (Mailpit):

  ```powershell
  wsl -e docker compose --profile mail-dev up -d --build
  ```

- No `.env` local: `APP_PUBLIC_URL=http://localhost:8080`, `MAIL_HOST=mailpit`, `MAIL_PORT=1025`,
  `MAIL_FROM=amigo@localhost`, `MAIL_STARTTLS=false` (o Mailpit não exige usuário nem senha e não oferece TLS). Os e-mails aparecem em
  `http://localhost:8025`.
- Uma conta de teste cadastrada em `http://localhost:8080/cadastro`.

## Testes automatizados

Os comandos oficiais estão em "Como rodar os testes" do [README](../../README.md) (backend com
`mvn verify` em container, frontend com `npm run lint && npm run format:check && npm run test:coverage`).

Esperado: tudo verde e cobertura ≥ 80% nas camadas de serviço do backend e na lógica do frontend.

## Roteiro manual

| # | Passo | Esperado |
|---|-------|----------|
| 1 | Em `/entrar`, tocar em **Esqueci minha senha** | abre `/esqueci-senha` |
| 2 | Enviar um e-mail em formato inválido | erro no campo, nada enviado (FR-004) |
| 3 | Enviar o e-mail da conta de teste | aviso "Se houver uma conta…"; no Mailpit chega a mensagem em até 1 min (SC-002) |
| 4 | Enviar um e-mail **sem** conta | **o mesmo aviso**, na mesma tela; nada no Mailpit (FR-003, SC-003) |
| 5 | Abrir o link da mensagem | tela de nova senha; o endereço perde o `#token=…` |
| 6 | Senha de 5 caracteres ou confirmação diferente | erro no campo; o mesmo link continua valendo (FR-012) |
| 7 | Nova senha válida + confirmação | vai para `/entrar` com "Senha alterada"; chega o aviso "Sua senha foi alterada" no Mailpit, sem senha nem link (FR-015) |
| 8 | Entrar com a senha **antiga** | recusado; com a **nova**, entra (SC-005) |
| 9 | Abrir o **mesmo link** de novo | "Este link não vale mais" + "Pedir um novo link" (SC-004) |
| 10 | Pedir dois links seguidos e abrir o primeiro | primeiro inválido; só o último funciona (FR-008) |
| 11 | Pedir 4 vezes seguidas para o mesmo e-mail | a 4ª resposta é igual, mas **não** chega e-mail (FR-005) |
| 12 | Esperar 30 min (ou, em teste, avançar o relógio) e abrir um link | "não vale mais" (FR-006) |
| 13 | Estar logado em dois navegadores, trocar a senha por um terceiro | os dois voltam ao login no próximo clique (FR-013) |
| 14 | Errar a senha 5 vezes (bloqueio), redefinir e entrar | entra sem esperar o bloqueio (FR-014) |
| 15 | Conferir os logs do backend (`docker compose logs backend`) | nenhum token, senha ou e-mail completo (FR-017) |
| 16 | Conferir a conta nos grupos | grupos, participações e resultado do sorteio iguais (FR-018) |
| 17 | Repetir 1 a 7 a 360 px e a 1280 px | sem rolagem horizontal, alvos de 44 px, foco visível |

## Sem SMTP configurado

Com `MAIL_HOST` vazio, o sistema sobe normalmente; o pedido responde igual, e o log mostra apenas
"e-mail não configurado: o link de redefinição não foi enviado" (sem o link). É o estado de qualquer
ambiente sem e-mail configurado.

## Produção (servidor-apps)

1. Preencher `APP_PUBLIC_URL=https://<AMIGO_DOMAIN>` e as variáveis `MAIL_*` da conta SMTP escolhida
   no `.env` do servidor (ver `docs/deploy.md`, seção "E-mail"). **Pendente do operador:** escolher e
   criar a conta SMTP (research R64).
2. Publicar pelo fluxo normal (`ci/publicacao`); a migração V9 roda na subida.
3. Fazer os passos 1, 3, 5 e 7 do roteiro no endereço real, com um e-mail de verdade, e conferir
   que a mensagem não cai no spam.
