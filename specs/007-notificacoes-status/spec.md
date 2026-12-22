# Feature Specification: Notificações de mudança de status do grupo

**Feature Branch**: `007-notificacoes-status`

**Created**: 2026-12-22

**Status**: Draft

**Input**: User description: "Quando houver alteração de status em um grupo de que o usuário participa, ele precisa receber uma notificação do sistema. Se tiver o sistema instalado como app, deve receber uma notificação tipo app; ou um e-mail."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Ser avisado por e-mail quando o status do grupo muda (Priority: P1)

Quem participa de um grupo fica sabendo que o sorteio foi feito, que foi desfeito ou que o grupo foi
finalizado mesmo sem estar com o sistema aberto. Sem nenhuma configuração, o aviso chega no e-mail da
conta, com o nome do grupo, o que mudou e um atalho para abri-lo.

**Why this priority**: hoje só quem está com a tela do grupo aberta percebe a mudança. O e-mail alcança
todos os participantes com conta, em qualquer aparelho, e já resolve o problema sozinho.

**Independent Test**: com três contas em um grupo e o sistema fechado para duas delas, realizar o sorteio
e conferir que as duas recebem um e-mail com o nome do grupo e o atalho, sem o nome de quem tiraram.

**Acceptance Scenarios**:

1. **Given** um grupo aguardando sorteio, **When** o organizador realiza o sorteio, **Then** cada
   participante com conta, menos o organizador, recebe o aviso de que o sorteio foi feito.
2. **Given** um grupo sorteado, **When** uma saída aprovada desfaz o sorteio, **Then** quem permaneceu,
   menos o organizador, recebe o aviso de que haverá um novo sorteio, sem o nome de quem saiu.
3. **Given** um grupo sorteado, **When** o evento passa e o grupo é finalizado, **Then** todos os
   participantes com conta, inclusive o organizador, recebem o aviso.
4. **Given** um aviso de sorteio, **When** a pessoa o lê, **Then** ele não diz quem ela nem seus
   dependentes tiraram; para ver, é preciso entrar no sistema.
5. **Given** uma pessoa sem sessão aberta, **When** ela usa o atalho, **Then** entra na conta e é levada
   direto ao grupo do aviso.

---

### User Story 2 - Receber a notificação como app (Priority: P2)

A pessoa instala o Amigo Secreto no celular ou computador, ativa as notificações e passa a receber os
avisos na área de notificações do aparelho, como em qualquer app, mesmo com ele fechado. Tocar no aviso
abre o grupo.

**Why this priority**: é o canal mais imediato e o pedido principal para quem instala, mas depende da
instalação e da permissão de cada pessoa; o e-mail cobre os demais.

**Independent Test**: instalar o app em um aparelho, ativar as notificações, fechar o app, realizar o
sorteio em outra conta e conferir que a notificação aparece e que tocar nela abre o grupo.

**Acceptance Scenarios**:

1. **Given** um aparelho compatível, **When** a pessoa usa o sistema, **Then** pode instalá-lo com nome e
   ícone próprios e abri-lo como app.
2. **Given** o app instalado, **When** a pessoa toca em "Ativar notificações", **Then** o aparelho pede a
   permissão e a tela mostra se os avisos ficaram ativos. A permissão nunca é pedida sem esse toque.
3. **Given** notificações ativas em ao menos um aparelho, **When** o status muda, **Then** a pessoa recebe
   a notificação em cada aparelho ativo e não recebe o e-mail da mesma mudança.
4. **Given** que nenhum aparelho ativo da pessoa pôde ser avisado, **When** a falha é percebida, **Then**
   o aviso segue por e-mail.
5. **Given** uma pessoa que sai da conta em um aparelho, **When** o status de um grupo dela muda,
   **Then** aquele aparelho não mostra mais avisos dessa conta.

---

### User Story 3 - Controlar os avisos (Priority: P3)

A pessoa vê em um só lugar como está sendo avisada e pode desligar as notificações do aparelho ou os
e-mails de status.

**Why this priority**: respeita quem não quer avisos, mas o valor principal já existe sem ela.

**Independent Test**: desligar os e-mails de status, realizar um sorteio e conferir que nenhum chega,
enquanto a recuperação de senha continua funcionando.

**Acceptance Scenarios**:

1. **Given** e-mails de status ligados, **When** a pessoa os desliga, **Then** deixa de recebê-los em
   todos os grupos, e os e-mails de segurança da conta continuam chegando.
2. **Given** notificações ativas em um aparelho, **When** a pessoa as desativa nele, **Then** só aquele
   aparelho deixa de recebê-las.
3. **Given** a permissão bloqueada no aparelho, **When** a pessoa abre os avisos, **Then** a tela explica
   que o bloqueio se desfaz nas configurações do aparelho.

---

### Edge Cases

- **Dependentes**: não têm conta e não recebem avisos. O responsável recebe um único aviso por mudança,
  tenha ou não dependentes no grupo.
- **Quem saiu ou foi removido**: não recebe avisos de mudanças posteriores do grupo. Quem teve a saída
  aprovada continua com o aviso próprio que já existe na tela inicial.
- **Tela do grupo aberta**: a atualização ao vivo continua; o aviso também é enviado.
- **Sorteio refeito**: é outra mudança e gera outro aviso.
- **Falha no envio**: nunca impede nem desfaz o sorteio, a saída ou a finalização.
- **Sistema parado na data do evento**: ao voltar, finaliza os grupos vencidos e avisa uma vez por grupo.
- **Aparelho usado por duas contas**: só recebe avisos da conta que está ativa nele.
- **iPhone e iPad**: a notificação só existe com o app instalado na tela de início; sem instalar, vale
  o e-mail, e a tela explica como instalar.
- **Aparelho sem suporte**: a opção de ativar não aparece como disponível, e o e-mail continua.

## Requirements *(mandatory)*

### Functional Requirements

**Quando avisar e quem recebe**

- **FR-001**: O sistema MUST avisar nestas três mudanças de status: sorteio realizado, sorteio desfeito
  e grupo finalizado.
- **FR-002**: Os destinatários MUST ser os participantes com conta que estão no grupo logo após a mudança.
- **FR-003**: Quem causou a mudança (o organizador, ao sortear ou aprovar uma saída) MUST NOT ser avisado
  dela. Na finalização, que é automática, todos são avisados.
- **FR-004**: Cada pessoa MUST receber no máximo um aviso por mudança em cada canal ou aparelho.
- **FR-005**: O aviso MUST ser enviado só depois de a mudança estar concluída, e uma falha de envio
  MUST NOT afetar a mudança nem os avisos das outras pessoas.

**Conteúdo**

- **FR-006**: O aviso MUST trazer o nome do grupo, o que mudou e um atalho para o grupo, em português.
- **FR-007**: O aviso MUST NOT conter quem tirou quem, nem o nome de quem saiu, nem itens de listas de
  desejos, em nenhum canal.
- **FR-008**: O atalho MUST exigir login e só mostrar o grupo a quem participa dele.

**Canais**

- **FR-009**: Quem não tem aparelho com notificações ativas MUST ser avisado por e-mail, salvo se o
  desligou.
- **FR-010**: Quem tem aparelho ativo MUST ser avisado nele e MUST NOT receber também o e-mail, exceto
  se nenhum aparelho puder ser avisado; nesse caso vale a FR-009.
- **FR-011**: O sistema MUST poder ser instalado como app, com nome e ícone próprios.
- **FR-012**: A permissão de notificação MUST ser pedida somente após um toque da pessoa em ativar.
- **FR-013**: Sair da conta, trocar a senha ou desativar no aparelho MUST encerrar os avisos ali, no
  primeiro e no último caso só daquele aparelho e, na troca de senha, de todos os aparelhos da conta.
- **FR-014**: Um aparelho que não aceita mais avisos MUST deixar de ser usado nos envios seguintes.

**Preferências e privacidade**

- **FR-015**: A pessoa MUST poder ver o estado dos avisos, ativá-los ou desativá-los no aparelho atual e
  ligar ou desligar os e-mails de status, que começam ligados.
- **FR-016**: Todo e-mail de status MUST indicar como desligar esses avisos. Desligá-los MUST NOT afetar
  os e-mails de segurança da conta.
- **FR-017**: Cada pessoa MUST ver e alterar somente os próprios avisos e aparelhos.
- **FR-018**: Registros da aplicação MUST NOT conter e-mails completos, identificadores de aparelhos nem
  o conteúdo dos avisos.

### Key Entities *(include if feature involves data)*

- **Aparelho com notificações**: autorização dada por uma conta para receber avisos em um aparelho. Uma
  conta pode ter vários; cada aparelho avisa uma conta por vez.
- **Preferência de avisos**: se a conta recebe e-mails de status.
- **Aviso de status**: uma mudança de status a comunicar a uma pessoa, com o grupo e o tipo da mudança;
  nunca o resultado do sorteio.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: 95% dos avisos chegam em até **1 minuto** após a mudança, com aparelho conectado e serviço
  de e-mail disponível.
- **SC-002**: **100%** dos participantes com conta e com ao menos um canal ligado têm um aviso enviado a
  cada mudança que devem receber.
- **SC-003**: **0** avisos revelam quem tirou quem ou chegam a quem não participa do grupo.
- **SC-004**: **0** sorteios, saídas ou finalizações falham ou são desfeitos por problema de envio.
- **SC-005**: Uma pessoa ativa as notificações em até **1 minuto** depois de instalar o app.
- **SC-006**: Tocar no aviso leva ao grupo certo em **100%** dos casos em que a pessoa ainda participa.

## Assumptions

- "Alteração de status" são as mudanças entre "Aguardando sorteio", "Sorteado" e "Finalizado". Ficam
  fora: entrada e saída de pessoas antes do sorteio, confirmações, mudança de data ou local, pedidos de
  saída e listas de desejos.
- "Ou um e-mail" significa alternativa: quem recebe no aparelho não recebe o e-mail da mesma mudança.
- O envio de e-mail usa o serviço configurado para a recuperação de senha (feature 006). Sem ele
  configurado, só as notificações no aparelho funcionam.
- A notificação no aparelho exige endereço seguro (HTTPS) e um aparelho compatível.
- As notificações passam pelo serviço de entrega do fabricante do navegador ou do aparelho; a proteção
  do conteúdo nesse caminho é decidida no `plan`.
- Fora do escopo: publicação em lojas de aplicativos, SMS, WhatsApp, central de avisos dentro do sistema,
  preferências por grupo e uso sem internet.
