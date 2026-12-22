# Contrato: telas — feature 007

Valem os padrões das features anteriores (360 px, alvos de 44 px, WCAG AA, estados de carregamento, sucesso e
erro, visual da 005).

| Rota | Acesso | Mudança |
|------|--------|---------|
| `/avisos` | 🔒 | nova |
| `/` | 🔒 | cartão de convite |
| todas as logadas | 🔒 | atalho "Avisos": sino no cabeçalho (celular) e item no menu lateral (768 px+) |

## `/avisos`

**"Neste aparelho"** — um destes estados:

| Situação | O que mostra |
|----------|--------------|
| servidor sem push | seção oculta |
| iPhone/iPad sem instalar | passo a passo: Compartilhar → Adicionar à Tela de Início → abrir por lá |
| navegador sem suporte | "Este navegador não recebe notificações. Você será avisado por e-mail." |
| pode ativar | botão **"Ativar notificações"** (só ele pede a permissão) |
| permissão bloqueada | "As notificações estão bloqueadas neste aparelho. Libere nas configurações dele." |
| ativo | "Notificações ativas" e botão **"Desativar neste aparelho"** |

Se o navegador permitir instalar, mostra também **"Instalar o app"**.

**"Por e-mail"** — chave **"Receber avisos de status por e-mail"**, com a explicação: "Usado quando nenhum
aparelho seu recebe notificações. Os e-mails de segurança da conta continuam." Oculta se o servidor não tem
e-mail.

Se a permissão ficar pendente ou for recusada, nenhum
aparelho é registrado. Falha ao registrar no servidor cancela a inscrição local e mostra o erro.

## Cartão na tela inicial

"Saiba na hora quando o sorteio acontecer", com **"Ativar avisos"** (leva a `/avisos`) e **"Agora não"**.
Aparece se o aparelho pode ser ativado, ou é iPhone sem instalar, e a pessoa não o dispensou.

## Sair da conta

Cancela a inscrição do aparelho, avisa o servidor e faz o logout, nesta ordem. Falha nos dois primeiros
passos não impede a saída.
