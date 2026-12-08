# Feature Specification: Recuperação de senha

**Feature Branch**: `006-recuperacao-senha`

**Created**: 2026-12-08

**Status**: Draft

**Input**: User description: "Recuperação de senha: permitir que o usuário que esqueceu a senha possa redefini-la com segurança (solicitação por e-mail, link/token com expiração e uso único, definição de nova senha)."

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Pedir a redefinição pelo e-mail (Priority: P1)

Uma pessoa que não lembra a senha toca em "Esqueci minha senha" na tela de login, informa o
e-mail da conta e recebe, na caixa de entrada, uma mensagem com um link para criar uma nova senha.
A tela sempre responde da mesma forma, exista ou não uma conta com aquele e-mail, para que ninguém
use o recurso para descobrir quem tem conta no sistema.

**Why this priority**: sem este passo ninguém consegue iniciar a recuperação; hoje quem esquece a
senha perde o acesso aos grupos e ao resultado do sorteio sem nenhuma saída (FR-006 da feature 001).

**Independent Test**: pedir a redefinição para um e-mail cadastrado e conferir que chega a
mensagem com o link; pedir para um e-mail não cadastrado e conferir que a tela mostra exatamente a
mesma resposta e que nenhuma mensagem é enviada.

**Acceptance Scenarios**:

1. **Given** um usuário cadastrado que esqueceu a senha, **When** ele informa o e-mail da conta na
   tela "Esqueci minha senha", **Then** a tela confirma que, se houver uma conta com aquele e-mail,
   uma mensagem com instruções foi enviada, e a mensagem chega à caixa de entrada com um link
   pessoal e temporário.
2. **Given** um e-mail sem conta no sistema, **When** alguém o informa na mesma tela, **Then** a
   tela mostra a mesma confirmação, no mesmo formato, e nenhuma mensagem é enviada.
3. **Given** um e-mail em formato inválido, **When** é informado, **Then** a tela pede um e-mail
   válido sem enviar nada.
4. **Given** um visitante na tela de login, **When** ele procura como recuperar a senha, **Then**
   encontra o atalho "Esqueci minha senha" e consegue voltar ao login a qualquer momento.

---

### User Story 2 - Definir a nova senha pelo link (Priority: P1)

Ao abrir o link recebido, a pessoa informa a nova senha (com confirmação), a senha é trocada e ela
é levada ao login para entrar com a nova senha. O link vale por tempo limitado e só pode ser usado
uma vez.

**Why this priority**: é o que efetivamente devolve o acesso; junto com a história 1 forma o menor
conjunto utilizável da funcionalidade.

**Independent Test**: com o link de uma solicitação, definir uma nova senha válida, entrar com ela
e conferir que a senha antiga deixou de funcionar e que o mesmo link não pode ser usado de novo.

**Acceptance Scenarios**:

1. **Given** um link válido, **When** a pessoa informa uma nova senha válida e a confirmação igual,
   **Then** a senha é trocada, o link deixa de valer e ela é levada ao login com aviso de sucesso.
2. **Given** uma senha trocada com sucesso, **When** a pessoa entra, **Then** só a nova senha é
   aceita; a antiga é recusada.
3. **Given** um link já usado, vencido ou inválido, **When** é aberto, **Then** a tela explica que
   o link não vale mais e oferece pedir um novo, sem revelar a qual conta ele pertenceu.
4. **Given** uma nova senha com menos de 8 caracteres ou uma confirmação diferente, **When** é
   enviada, **Then** a troca é recusada com mensagem clara e o link continua valendo para nova
   tentativa dentro do prazo.
5. **Given** que a senha foi trocada, **When** havia sessões abertas da conta em outros
   aparelhos, **Then** essas sessões são encerradas e o acesso exige a nova senha.

---

### User Story 3 - Proteção contra abuso e aviso ao dono da conta (Priority: P2)

O recurso não pode ser usado para incomodar, bloquear ou invadir contas alheias. Pedidos
repetidos são limitados, apenas o link mais recente de uma conta vale, e o dono da conta é avisado
por e-mail quando a senha dele é trocada, para perceber rapidamente se não foi ele.

**Why this priority**: a funcionalidade já entrega valor sem esta história, mas expõe todos os
usuários a abuso se ela faltar; por isso vem logo em seguida.

**Independent Test**: pedir a redefinição várias vezes seguidas para o mesmo e-mail e conferir o
limite e a invalidação dos links anteriores; trocar a senha e conferir o aviso recebido.

**Acceptance Scenarios**:

1. **Given** vários pedidos seguidos para o mesmo e-mail em pouco tempo, **When** o limite é
   atingido, **Then** novos pedidos não geram mais mensagens por um período, e a tela continua
   respondendo da mesma forma genérica.
2. **Given** dois pedidos sucessivos para a mesma conta, **When** o segundo link é gerado, **Then**
   o primeiro deixa de valer e apenas o mais recente pode ser usado.
3. **Given** uma troca de senha concluída, **When** ela termina, **Then** o dono da conta recebe uma
   mensagem avisando da troca, sem conter a senha nem links de acesso.
4. **Given** repetidas tentativas com links inventados ou adulterados, **When** o limite é atingido,
   **Then** novas tentativas são temporariamente bloqueadas.

---

### Edge Cases

- **E-mail inexistente**: a resposta, o texto e o tempo percebido da tela são os mesmos de um
  e-mail existente; nenhuma mensagem é enviada.
- **Pedido em uma conta bloqueada por tentativas de login**: o pedido é aceito normalmente, e a
  troca de senha concluída libera o login da conta.
- **Link aberto depois de a senha ter sido trocada por outro link**: tratado como link inválido.
- **Link aberto depois do prazo**: explica que venceu e oferece pedir um novo.
- **Mensagem não chega** (caixa de spam, e-mail errado, falha do serviço de e-mail): a tela de
  pedido não revela o problema; o usuário pode pedir de novo respeitando o limite, e a falha de envio
  fica registrada para a operação sem expor dados da conta.
- **Usuário logado pedindo a redefinição**: o recurso é público e funciona igual; a troca encerra
  também a sessão atual.
- **Pessoa que nunca pediu recebe a mensagem**: a mensagem diz que, se não foi ela, pode ignorá-la;
  nada muda na conta até o link ser usado.
- **Troca por link sem o e-mail ter sido conferido**: o link só existe na caixa de entrada do dono
  do e-mail, que é o que comprova a posse da conta.
- **Mesma senha anterior**: usar a senha atual como nova é permitido e tratado como qualquer troca.
- **Dependentes e sorteio**: a troca de senha não altera grupos, participações, dependentes nem
  resultados de sorteio da conta.

## Requirements *(mandatory)*

### Functional Requirements

**Pedido de redefinição**

- **FR-001**: A tela de login MUST oferecer o atalho "Esqueci minha senha", que leva a uma tela
  pública onde a pessoa informa o e-mail da conta. Isto substitui a regra da feature 001 que
  proibia essa opção (FR-006 daquela feature).
- **FR-002**: Ao receber um pedido para um e-mail de conta existente, o sistema MUST enviar ao
  e-mail uma mensagem em português com um link pessoal e temporário para definir a nova senha.
- **FR-003**: A resposta ao pedido MUST ser idêntica (texto, formato e comportamento da tela)
  quando o e-mail tem conta, quando não tem e quando o limite de pedidos foi atingido, para não
  revelar quais e-mails estão cadastrados.
- **FR-004**: O sistema MUST validar o formato do e-mail e recusar entradas inválidas sem enviar
  mensagem.
- **FR-005**: O sistema MUST limitar os pedidos por e-mail e por origem em curto intervalo; acima
  do limite, não envia novas mensagens e mantém a mesma resposta genérica (FR-003).

**Link de redefinição**

- **FR-006**: Cada link MUST ser exclusivo de uma conta, impossível de adivinhar na prática e MUST
  expirar após **30 minutos** da geração.
- **FR-007**: Cada link MUST poder ser usado **uma única vez**; após uma troca bem-sucedida ele
  deixa de valer.
- **FR-008**: Ao gerar um novo link para uma conta, o sistema MUST invalidar todos os links
  anteriores ainda pendentes dessa conta.
- **FR-009**: O sistema MUST NOT manter o link em uma forma que permita usá-lo caso o banco de
  dados seja exposto; só quem recebeu a mensagem consegue usar o link.
- **FR-010**: Link inexistente, vencido, já usado ou invalidado MUST resultar em uma única
  mensagem de "link inválido ou vencido", que não revela a conta nem o motivo exato, e oferece
  pedir um novo.
- **FR-011**: O sistema MUST limitar tentativas repetidas com links inválidos em curto intervalo,
  bloqueando temporariamente novas tentativas.

**Nova senha**

- **FR-012**: A tela de nova senha MUST exigir a senha e sua confirmação e aplicar a mesma regra
  de senha do cadastro (mínimo de 8 caracteres), recusando com mensagem clara quando a regra ou a
  confirmação falharem, sem consumir o link.
- **FR-013**: Concluída a troca, o sistema MUST guardar a nova senha com a mesma proteção das
  demais senhas, encerrar **todas** as sessões abertas dessa conta e levar a pessoa ao login com
  aviso de sucesso. O sistema MUST NOT iniciar sessão automaticamente nem expor a senha em
  qualquer mensagem, tela ou registro.
- **FR-014**: Concluída a troca, o sistema MUST remover qualquer bloqueio temporário de login que
  estivesse ativo para a conta.
- **FR-015**: Concluída a troca, o sistema MUST enviar ao e-mail da conta um aviso de que a senha
  foi alterada, sem a senha e sem link de acesso, orientando a procurar suporte caso a troca não
  tenha sido feita pela própria pessoa.

**Segurança e privacidade**

- **FR-016**: As telas e os acessos de recuperação (pedido, abertura do link, troca) MUST ser
  públicos, sem exigir login, e MUST NOT expor nenhum dado de usuários, grupos ou sorteios.
- **FR-017**: O link e qualquer dado pessoal MUST NOT aparecer em registros (logs) da aplicação
  nem em mensagens de erro; falhas de envio de e-mail MUST ser registradas sem o link e sem
  revelar o e-mail completo.
- **FR-018**: A troca de senha MUST NOT alterar grupos, participações, dependentes nem resultados
  de sorteio (princípio do sigilo do amigo secreto continua valendo).
- **FR-019**: A mensagem de recuperação MUST informar o prazo de validade e orientar que quem não
  pediu a troca pode ignorá-la.

### Key Entities *(include if feature involves data)*

- **Pedido de redefinição**: autorização temporária para trocar a senha de uma conta. Atributos:
  conta dona, momento de geração, momento de expiração, situação (pendente, usado, invalidado ou
  vencido) e momento de uso. Relaciona-se a uma única conta; uma conta pode ter vários pedidos ao
  longo do tempo, mas só um pendente por vez.
- **Usuário** (existente): ganha a capacidade de ter a senha trocada por este fluxo; e-mail
  continua único e identifica a conta.
- **Mensagens de e-mail**: duas mensagens do sistema, o link de redefinição e o aviso de senha
  alterada. Não carregam senha, e a primeira carrega o link pessoal.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Um usuário que esqueceu a senha recupera o acesso em até **3 minutos**, do toque em
  "Esqueci minha senha" até entrar com a nova senha, sem ajuda de terceiros.
- **SC-002**: A mensagem com o link chega à caixa de entrada em até **1 minuto** em 95% dos pedidos
  de contas existentes.
- **SC-003**: **100%** dos pedidos, para e-mails com e sem conta, recebem a mesma resposta na tela,
  de modo que não é possível descobrir quem tem conta.
- **SC-004**: **0** links funcionam depois de usados uma vez, depois de 30 minutos ou depois de um
  novo pedido da mesma conta.
- **SC-005**: Após a troca, **100%** das sessões antigas da conta deixam de funcionar e a senha
  anterior deixa de ser aceita.
- **SC-006**: Pelo menos 90% das pessoas que iniciam a recuperação conseguem concluí-la na primeira
  tentativa, sem erro de entendimento nas telas.

## Assumptions

- Hoje o sistema não envia e-mails (feature 001, fora de escopo). Esta é a primeira funcionalidade
  que depende de envio de e-mail, e o serviço de envio (caixa remetente e credenciais) será
  fornecido pelo ambiente do operador; a escolha e a configuração ficam para o `plan`.
- O prazo de validade do link é de 30 minutos e os limites de abuso usam valores padrão
  conservadores (ex.: poucos pedidos por hora por e-mail e por origem); valores exatos ficam
  para o `plan`.
- O e-mail cadastrado é verdadeiro e pertence ao usuário; a posse da caixa de entrada é a prova de
  identidade desta recuperação. Não há perguntas secretas, SMS nem recuperação por suporte humano.
- Não existe papel de administrador que redefina a senha de outra pessoa; quem perdeu acesso ao
  próprio e-mail está fora do escopo.
- O "suporte" citado no aviso de senha alterada (FR-015) é quem opera o sistema, indicado por um
  contato configurável; dentro do sistema não há papel de administrador.
- O cadastro, o login e as regras de senha (mínimo de 8 caracteres) permanecem como na feature 001;
  só muda a regra FR-006 daquela feature, que passa a oferecer a recuperação.
- A constituição do projeto (Princípio III) lista as rotas públicas permitidas; ao implementar,
  essa lista precisa ser atualizada para incluir as de recuperação de senha, tratada como mudança
  deliberada de governança no `plan`.
- Idioma da interface e das mensagens: português do Brasil, com o mesmo visual da feature 005.
- Fora do escopo: alterar a senha estando logado (troca voluntária), mudar o e-mail da conta,
  login em duas etapas e notificações por outros canais.
