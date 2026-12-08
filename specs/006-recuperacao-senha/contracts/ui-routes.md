# Contrato: telas — feature 006

Duas rotas novas e uma mudança em `/entrar`. Valem os mesmos padrões das features anteriores
(360px+, alvos de 44px, WCAG AA, estados de carregamento/sucesso/erro, pt-BR, visual da 005 —
Constituição VI). Ambas as rotas são **públicas**: ficam fora de `GuestOnly` e de `RequireAuth`
(research R72), no `Layout` comum.

| Rota | Acesso | Requisitos |
|------|--------|-----------|
| `/entrar` | visitante (mudança) | FR-001 |
| `/esqueci-senha` | público (nova) | FR-001 a FR-005 |
| `/redefinir-senha` | público (nova), link do e-mail | FR-006 a FR-014 |

## `/entrar` (mudança)

- Abaixo da senha, link **"Esqueci minha senha"** para `/esqueci-senha` (alvo de 44 px).
- Ao chegar de uma troca concluída (`location.state.senhaRedefinida`), mostra no topo um aviso de
  sucesso: "Senha alterada. Entre com a nova senha." (`Notice` de tom sucesso).
- Substitui a regra da 001 que proibia o atalho (FR-006 da 001).

## `/esqueci-senha`

- Título "Esqueci minha senha" e uma frase: "Informe o e-mail da sua conta e enviaremos um link para
  criar uma nova senha."
- Campo **E-mail** (`type=email`, `autocomplete=email`) e botão **"Enviar link"** (carregando enquanto envia).
- E-mail em formato inválido: erro no campo, sem chamada (FR-004).
- Depois do envio (qualquer e-mail válido, mesma resposta `202`): o formulário é substituído por um
  aviso fixo: "Se houver uma conta com esse e-mail, enviamos as instruções. O link vale por 30
  minutos. Confira também a caixa de spam." e o botão "Voltar para entrar". **O texto não varia**
  com a existência da conta (FR-003).
- Falha de rede ou `5xx`: aviso de erro "Não foi possível enviar agora. Tente de novo." com o
  formulário mantido. Não há `429` nesta rota.
- Links: "Voltar para entrar" sempre disponível (US1-4).

## `/redefinir-senha`

Endereço vindo do e-mail: `/redefinir-senha#token=<token>` (research R62).

1. **Ao abrir**: lê o token do fragmento e **o apaga do endereço** (`history.replaceState`). Sem token
   no fragmento: tratado como link inválido. Enquanto confere (`POST /password-reset/check`), mostra
   o indicador de carregamento.
2. **Link inválido** (`422 reset-link-invalid`, sem token ou `429`): "Este link não vale mais. Pode ter
   vencido, já sido usado ou ter sido substituído por um pedido mais novo." + botão **"Pedir um novo
   link"** (leva a `/esqueci-senha`) e "Voltar para entrar". Em `429`, a mensagem do limite com o
   tempo de espera.
3. **Link válido**: formulário com **Nova senha** e **Confirmar nova senha** (`autocomplete=new-password`), com a dica "De 8 a 64 caracteres". Erros no campo: regra de senha do
   cadastro (8–64 caracteres, até 72 bytes) e "As senhas não conferem."; nada é enviado enquanto
   houver erro.
4. **Enviar** ("Salvar nova senha", carregando): `POST /password-reset/confirm` com `token` e `password`.
   - `204` → navega para `/entrar` com o aviso de sucesso (substitui o histórico).
   - `422` (venceu enquanto digitava) → troca para o estado "link inválido".
   - `400` → mostra a mensagem do campo; o link continua valendo.
   - Rede/`5xx` → erro no topo do formulário, sem perder o que foi digitado.

Segurança de tela: o token nunca é exibido nem gravado em armazenamento do navegador; a página
não envia o token por URL; o usuário continua deslogado depois da troca (sem sessão automática).

## Mensagens de e-mail (conteúdo, texto simples)

| Mensagem | Quando | Conteúdo |
|----------|--------|----------|
| **Redefinição de senha** | depois do pedido, só se há conta e o limite permite | Assunto "Redefinição de senha — Amigo Secreto". Saudação com o nome; o link `…/redefinir-senha#token=…`; "O link vale por 30 minutos e só pode ser usado uma vez."; "Se você não pediu, ignore esta mensagem: nada muda na sua conta." |
| **Senha alterada** | depois da troca concluída | Assunto "Sua senha foi alterada — Amigo Secreto". Data e hora (Brasília); "Se não foi você, fale com {contato}." (`APP_SUPPORT_CONTACT`; vazio = o remetente `MAIL_FROM`) Sem senha, sem link |
