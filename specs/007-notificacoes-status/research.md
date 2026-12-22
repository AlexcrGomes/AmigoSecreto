# Research: Notificações de mudança de status do grupo

Decisões da feature 007, numeradas em sequência às anteriores (a 006 parou em R75).

## R76. Quais eventos geram aviso e para quem (FR-001 a FR-003)

**Decision**: reaproveitar os eventos de domínio que já existem, sem alterá-los:

| Evento | Aviso | Destinatários |
|--------|-------|---------------|
| `GroupDrawnEvent` | `DRAWN` | contas do grupo, menos o organizador |
| `DrawUndoneEvent` | `DRAW_UNDONE` | contas que ficaram, menos o organizador |
| `GroupFinishedEvent` | `FINISHED` | todas as contas do grupo |

"Conta" é o membro sem responsável (`guardian_id` nulo). Só o organizador sorteia e aprova saídas,
então ele é sempre o autor nos dois primeiros casos, e o evento não precisa levar quem agiu.

**Alternatives considered**: incluir `GroupUpdatedEvent` e `ParticipantsChangedEvent` — não são mudança
de status (Assumptions da spec).

## R77. Fila no próprio banco (FR-004, FR-005, SC-002, SC-004)

**Decision**: um ouvinte `@TransactionalEventListener(BEFORE_COMMIT)` grava uma linha por destinatário em
`status_notice`, **na mesma transação** da mudança. O envio acontece depois, fora dela:

1. após o commit, um sinal `@Async` acorda o entregador; uma tarefa a cada 15 s cobre o que sobrou;
2. o entregador reserva lotes de `PENDING` (`FOR UPDATE SKIP LOCKED`), marca `SENDING` e confirma;
3. envia sem transação aberta, com no máximo 4 envios simultâneos;
4. grava `SENT`, `SKIPPED` (nenhum canal ligado), `FAILED` ou volta a `PENDING` para nova tentativa.

Nova tentativa só quando se sabe que nada foi entregue (conexão recusada, `429`, `5xx`, erro temporário
do SMTP): até 3, com espera de 30 s e 2 min. Aviso com mais de 24 h vira `FAILED`.

**Rationale**: os destinatários ficam fixados no instante da mudança, e um reinício entre a mudança e o
envio não perde avisos. Se a mudança for desfeita (rollback), as linhas somem junto.

**Risco aceito**: se o processo cair *durante* um envio, a linha fica `SENDING` e não se sabe se saiu. Ela
vira `FAILED` após 10 min, sem reenvio, porque a FR-004 proíbe duplicar. A janela é de segundos.

**Alternatives considered**: só `@Async` após o commit, como na 006 — perde os avisos num reinício, e o
sorteio, ao contrário do pedido de senha, não pode ser repetido pelo usuário. Broker (RabbitMQ, Kafka) —
proibitivo para o porte (Princípio VIII).

## R78. Notificação no aparelho: Web Push com PWA (FR-011, US2)

**Decision**: tornar o frontend instalável (manifesto, ícones e service worker) e usar o padrão **Web Push**
(RFC 8030) com VAPID (RFC 8292). Funciona em Android, computador e iPhone/iPad 16.4+; no iPhone só com o
app na tela de início e com o pedido de permissão feito por um toque.

**Rationale**: é padrão aberto, sem conta de fornecedor, sem SDK de terceiros na página e sem mudar a CSP.

**Alternatives considered**: Firebase Cloud Messaging ou OneSignal — SDK externo, conta e dados em
terceiro; app nativo — lojas estão fora do escopo.

## R79. Biblioteca de Web Push no backend

**Decision**: dependência nova `com.zerodeplibs:zerodep-web-push-java` **2.1.5**, usada com o `HttpClient`
do JDK.

**Rationale**: cifrar o conteúdo (RFC 8291) e assinar o VAPID é criptografia que não convém escrever à mão.
Conferido em 2026-12-22: Java 11+, licença MIT, nenhuma dependência de execução obrigatória, última versão
de 2025-12-31, repositório com atividade recente e nenhum registro na base OSV. O projeto é pequeno (poucos
usuários), por isso fica atrás da interface `PushSender`, para ser trocado sem tocar no resto.

A primeira tarefa do backend prova a biblioteca no JDK 25: decifra em teste uma mensagem gerada por ela.
Se falhar, a alternativa é implementar atrás da mesma interface com o JDK 25 (KDF/HKDF, ECDH, AES-GCM),
validado pelo vetor de teste da RFC 8291.

**Alternatives considered**:

- `nl.martijndwars:web-push` 5.1.2: exige outras bibliotecas em execução (criptografia, JWT, HTTP).
- `com.interaso:webpush` 1.3.0: manutenção em dia, mas traz a biblioteca padrão do Kotlin.
- Notificação sem conteúdo, buscando o texto na API ao chegar: a sessão dura 8 h, então quase sempre
  apareceria só um texto genérico.

## R80. Conteúdo e sigilo (FR-006, FR-007, Princípio I)

**Decision**: o conteúdo é montado só com o tipo do aviso, o nome e o ID do grupo:

| Tipo | Texto |
|------|-------|
| `DRAWN` | "O sorteio foi realizado! Abra o grupo para ver quem você tirou." |
| `DRAW_UNDONE` | "O sorteio foi desfeito porque alguém saiu. Aguarde um novo sorteio." |
| `FINISHED` | "O evento aconteceu e o grupo foi finalizado." |

O módulo `notification` **não depende** do módulo `draw`; um teste verifica isso. O conteúdo vai cifrado de
ponta a ponta até o navegador, e o serviço de entrega vê só o tamanho e o destino. No e-mail, o nome do
grupo entra apenas no corpo, em uma linha só, nunca no assunto.

## R81. Escolha do canal (FR-009, FR-010, FR-014)

**Decision**: no momento do envio, para cada aviso:

1. há aparelhos ativos → envia a todos; se **pelo menos um** for aceito (`2xx`), termina sem e-mail;
2. `404`/`410` → apaga o aparelho;
3. nenhum aceito, ou nenhum aparelho → e-mail, se ligado e configurado;
4. sem e-mail possível: `SKIPPED` se desligado ou não configurado; falha temporária de aparelho volta à fila.

Validade no serviço de entrega: 24 h, para o aparelho desligado receber depois. Tempo limite: 10 s.

**Limite conhecido**: "aceito" significa aceito pelo serviço de entrega, não exibido. Um app recém-desinstalado
pode ser aceito uma última vez antes de o serviço responder `410`.

## R82. Endereço do aparelho é dado de entrada perigoso (SSRF, Princípio III)

**Decision**: o servidor faz `POST` no endereço enviado pelo navegador, então ele é validado no cadastro **e**
antes do envio: `https`, porta 443, sem usuário/senha, até 2048 caracteres e domínio em lista permitida
configurável — `fcm.googleapis.com`, `*.push.services.mozilla.com`, `*.push.apple.com`,
`*.notify.windows.com`. O `HttpClient` não segue redirecionamentos. As chaves são conferidas (ponto P-256
válido e 16 bytes). Até 10 aparelhos por conta: o mais antigo sai. Endereço e chaves nunca vão a log nem a
URL.

## R83. Vida do vínculo aparelho–conta (FR-013, FR-017)

**Decision**:

- **Ativar** (toque da pessoa): cria a inscrição e a registra na conta da sessão. Se o endereço já era de
  outra conta, passa para a atual.
- **Sair da conta**: o frontend cancela a inscrição no navegador, avisa o servidor e então faz o logout. O
  cancelamento local vem primeiro: mesmo sem rede para o servidor, o endereço deixa de valer.
- **Abrir o app logado**: se há inscrição no navegador, pergunta ao servidor se ela é desta conta; se não
  for, cancela-a. Nunca transfere sem o toque.
- **Trocar a senha**: apaga todos os aparelhos da conta, na mesma transação da troca (módulo da 006).
- **Sessão expirada** (8 h) **não** desativa: é justamente quando o aviso é útil.

**Rationale**: vincular à sessão faria os avisos pararem após 8 h.

## R84. Chaves VAPID e configuração

**Decision**: `VAPID_PUBLIC_KEY`, `VAPID_PRIVATE_KEY` (Base64 do DER, uma linha) e `VAPID_SUBJECT`
(opcional; padrão `APP_PUBLIC_URL`). Sem as chaves o app sobe, a opção não aparece e tudo segue por e-mail.
Com chave inválida, par que não combina ou só uma das duas, o app **não sobe**, com mensagem que não
mostra o valor (mesma regra da `DRAW_ENCRYPTION_KEY`). Trocar as chaves invalida todos os aparelhos.

## R85. E-mail compartilhado com a 006

**Decision**: extrair a criação do `JavaMailSender` de `PasswordResetMailConfig` para um pacote `mail`
(`MailConfig`, `MailProperties`, `MailMessageSender`), usado pelos dois módulos. O texto continua simples,
em pt-BR. O rodapé diz como desligar: "Para não receber estes avisos, acesse {APP_PUBLIC_URL}/avisos"
(FR-016), página que exige login.

**Alternatives considered**: descadastro por link sem login — criaria rota pública e emenda à constituição
sem necessidade.

## R86. Preferência (FR-015)

**Decision**: coluna `status_email_enabled` em `app_user`, padrão `true`, inclusive para contas existentes.
Só o aviso de status a consulta; os e-mails de segurança a ignoram.

## R87. PWA sem biblioteca

**Decision**: `public/manifest.webmanifest`, ícones PNG (192, 512, 512 *maskable*, 180 para a Apple) e
`public/sw.js` escritos à mão. O service worker trata só `push` e `notificationclick`, **sem cache**: o uso
sem internet está fora do escopo, e um cache errado prenderia versões antigas. No toque, só aceita caminho
interno, foca uma janela já aberta ou abre outra. Sem sessão, `/entrar?voltar=…` já leva ao grupo.

O nginx passa a servir o manifesto com o tipo certo e o `sw.js` com `no-cache`. A CSP não muda.

**Alternatives considered**: `vite-plugin-pwa`/Workbox — dependência nova para cache que não queremos.

## R88. Telas (US2, US3, Princípio VI)

**Decision**: página **`/avisos`**, aberta por um sino no cabeçalho do celular e por um item no menu lateral.
A barra de abas não ganha uma quinta aba: não cabe em 360 px com alvos de 72 px. Na tela inicial, um cartão
convida a ativar ou instalar; dispensado, não volta naquele aparelho (`localStorage`, só um marcador, nenhum
dado pessoal ou token).

Quem usa o navegador sem instalar também pode ativar, onde houver suporte. No iPhone sem instalar, a página
mostra o passo a passo "Compartilhar → Adicionar à Tela de Início".

## R89. Retenção

**Decision**: tarefa diária apaga avisos encerrados com mais de 7 dias, como os pedidos de senha (R70).

## R90. Testes

- **Primeiro (TDD)**: destinatários, escolha de canal, conteúdo sem pares, validação do endereço.
- **Integração (PostgreSQL real)**: fila gravada com a mudança e desfeita no rollback; dois entregadores não
  enviam o mesmo aviso; sorteio conclui com SMTP e push fora do ar; troca de senha apaga aparelhos; uma conta
  não vê nem remove aparelho de outra; logs sem endereço, e-mail ou conteúdo.
- **Serviço de entrega**: servidor HTTP local falso, com a lista permitida trocada só no teste.
- **Frontend**: página, cartão, logout, conta trocada e o `sw.js` real com `self` simulado.
- **Manual**: Android e iPhone reais, em endereço HTTPS. O CI não cobre isso.

## Fontes

- [Web Push no iOS (WebKit)](https://webkit.org/blog/13878/web-push-for-web-apps-on-ios-and-ipados/)
- [zerodep-web-push-java](https://github.com/st-user/zerodep-web-push-java)
- [JEP 510: Key Derivation Function API](https://openjdk.org/jeps/510)
- RFC [8030](https://datatracker.ietf.org/doc/html/rfc8030), [8291](https://datatracker.ietf.org/doc/html/rfc8291) e [8292](https://datatracker.ietf.org/doc/html/rfc8292)
