# Feature Specification: Animação divertida ao revelar o amigo secreto

**Feature Branch**: `008-animacao-revelacao`

**Created**: 2026-12-22

**Status**: Aprovada em 2026-12-22

**Input**: User description: "gere uma animação divertida quando revelar o amigo secreto"

Complementa as features 001 (Revelar/Ocultar), 003 (lista de desejos junto do nome), 004 (cartões dos
dependentes) e 005 (visual). Substitui a transição curta do nome definida na 005 (US2, cenário 2); as
regras de sigilo dela continuam iguais.

## User Scenarios & Testing *(mandatory)*

### User Story 1 - Abrir o presente para descobrir quem tirou (Priority: P1)

Depois do sorteio, a pessoa toca em "Revelar" e, no próprio cartão, um presente balança criando
suspense. A tampa salta, confetes se espalham e o nome de quem ela tirou aparece em destaque. Em poucos
segundos o movimento acaba e ficam na tela o nome, o valor do presente e a lista de desejos. No cartão
de cada dependente, o responsável vive o mesmo momento.

**Why this priority**: é o pedido em si; a revelação é o ponto alto do amigo secreto e hoje dura um
instante.

**Independent Test**: num grupo sorteado, com um dependente, revelar o próprio amigo e o do dependente;
nos dois cartões o presente abre, os confetes aparecem e o nome fica parado e legível no fim.

**Acceptance Scenarios**:

1. **Given** um grupo sorteado com o nome oculto, **When** a pessoa toca em "Revelar", **Then** o
   presente balança, abre com confetes e mostra o nome, que termina parado e legível.
2. **Given** o cartão de um dependente, **When** o responsável toca em "Revelar", **Then** a mesma
   animação acontece só naquele cartão, e os outros não mudam.
3. **Given** a animação terminada, **When** a pessoa olha o cartão, **Then** vê o nome, o valor do
   presente (se houver) e a lista de desejos, sem presente nem confetes cobrindo o conteúdo.
4. **Given** o nome revelado, **When** a pessoa toca em "Ocultar" e depois em "Revelar", **Then** o nome
   some na hora e a animação acontece de novo.
5. **Given** o nome ainda não mostrado, **When** alguém examina a tela, o conteúdo da página ou a leitura
   de um leitor de tela, **Then** não encontra o nome nem pista dele.

---

### User Story 2 - Descobrir o resultado sem movimento ou sem ver a tela (Priority: P1)

Quem pede menos movimento no aparelho recebe o resultado direto. Quem usa leitor de tela ouve o nome
quando ele aparece, e quem usa só o teclado revela e oculta sem perder o lugar.

**Why this priority**: movimento pode causar mal-estar, e o resultado é a informação principal do
sistema; ninguém pode ficar sem ele por causa de um enfeite.

**Independent Test**: com "reduzir movimento" ativo, revelar e conferir que não há presente balançando
nem confetes; depois, com leitor de tela e só com o teclado, revelar e ocultar.

**Acceptance Scenarios**:

1. **Given** "reduzir movimento" ativo, **When** a pessoa toca em "Revelar", **Then** o nome aparece
   direto, sem suspense, movimento nem confetes.
2. **Given** um leitor de tela, **When** o nome aparece, **Then** ele é anunciado uma única vez, com a
   indicação de quem é o resultado, e os enfeites não são lidos.
3. **Given** o foco do teclado em "Revelar", **When** a pessoa o aciona, **Then** ao fim o foco está no
   botão "Ocultar" do mesmo cartão, sem ter ido para outro lugar da página.

---

### User Story 3 - Não ficar presa quando algo dá errado (Priority: P2)

Se o resultado demora, o presente continua balançando com a indicação de que está carregando. Se a
busca falha, a animação para, o cartão volta ao estado oculto com a mensagem de erro e a pessoa pode
tentar de novo.

**Why this priority**: acontece menos, mas uma animação sem fim impediria de ver o resultado.

**Independent Test**: simular demora e falha na busca; na demora, o nome aparece quando chega; na falha,
a mensagem aparece e "Revelar" funciona de novo.

**Acceptance Scenarios**:

1. **Given** uma busca demorada, **When** o resultado chega, **Then** o presente abre em seguida.
2. **Given** uma busca que falha, **When** a falha ocorre, **Then** a animação para, a mensagem aparece,
   o nome segue oculto e "Revelar" tenta de novo.

---

### Edge Cases

- **Sorteio desfeito durante a animação ou com o nome na tela**: a animação para e o nome some na hora,
  como hoje; o resultado antigo não aparece depois.
- **Sair da tela no meio da animação**: nada continua rodando; ao voltar, o nome está oculto.
- **Trocar de aba dentro do grupo ou atualização ao vivo com o nome revelado**: a animação não se repete
  e o nome não some; só um novo "Revelar" a toca.
- **Toques repetidos em "Revelar"**: contam como um só.
- **Dois cartões revelados quase juntos**: cada um tem a própria animação, sem interferência.
- **Nome muito longo**: quebra em linhas, sem corte nem rolagem horizontal.
- **"Reduzir movimento" ativado durante a animação**: o movimento para e o nome aparece direto, se já
  tiver chegado.
- **Aparelho ou navegador que não desenha a animação**: o nome aparece do mesmo jeito.

## Requirements *(mandatory)*

### Functional Requirements

**A animação**

- **FR-001**: Ao revelar, o sistema MUST mostrar, no próprio cartão, um presente que balança, abre com
  confetes e dá lugar ao nome.
- **FR-002**: A animação MUST ser a mesma no cartão do próprio amigo secreto e no de cada dependente, e
  acontecer somente no cartão acionado.
- **FR-003**: Com o resultado disponível, o nome MUST estar legível em até 2 segundos após o toque, e todo
  movimento MUST terminar em até 4 segundos após o toque. Se o resultado demorar mais que o suspense,
  os prazos contam da chegada dele: nome em até 1 segundo e fim do movimento em até 3.
- **FR-004**: No fim, o nome MUST ficar parado, em destaque e legível, e os enfeites MUST sair da tela.
- **FR-005**: A animação MUST acontecer a cada "Revelar" e MUST NOT se repetir por outro motivo.
- **FR-006**: Os enfeites MUST NOT bloquear toques, causar rolagem horizontal nem piscar mais de três
  vezes por segundo.

**Sigilo**

- **FR-007**: Antes de "Revelar", e durante o suspense, o nome MUST NOT existir na tela, no conteúdo da
  página nem para leitores de tela.
- **FR-008**: A animação MUST NOT dar pistas do resultado: é igual para qualquer nome e não mostra nomes
  de participantes.
- **FR-009**: Nada do resultado MUST ir para registros ou para o armazenamento do aparelho, e "Ocultar"
  MUST continuar escondendo o nome na hora e descartando o resultado nas mesmas condições de hoje.

**Acessibilidade**

- **FR-010**: Com "reduzir movimento", o sistema MUST mostrar o resultado assim que ele chegar, sem
  suspense, movimento ou confetes.
- **FR-011**: O nome MUST ser anunciado uma vez a leitores de tela quando aparecer, identificando de quem
  é o resultado; presente e confetes MUST ser ignorados por eles.
- **FR-012**: O foco do teclado MUST permanecer no botão de ação do cartão, que passa de "Revelar" para
  "Ocultar", inclusive após um erro.

**Demora e erro**

- **FR-013**: Durante a espera, o cartão MUST indicar que está carregando, inclusive a leitores de tela.
- **FR-014**: Se a busca falhar, a animação MUST parar, e o cartão MUST voltar ao estado oculto com a
  mensagem de erro e permitir nova tentativa.
- **FR-015**: Mostrar o nome MUST NOT depender de a animação conseguir rodar no aparelho.

## Success Criteria *(mandatory)*

### Measurable Outcomes

- **SC-001**: Em **100%** das revelações com resultado disponível, o nome fica legível em até **2
  segundos** e tudo está parado em até **4 segundos** após o toque.
- **SC-002**: **0** ocorrências do nome na tela, no conteúdo da página, em registros ou no armazenamento
  do aparelho antes da revelação.
- **SC-003**: Com "reduzir movimento", **0** elementos animados na revelação.
- **SC-004**: Em **100%** das falhas de busca, a pessoa vê a mensagem e consegue tentar de novo sem
  recarregar a página.
- **SC-005**: A revelação funciona sem rolagem horizontal em 360, 768 e 1280px de largura.
- **SC-006**: Revelar e ocultar são concluídos só com o teclado, com o nome anunciado **uma** vez.

## Assumptions

- O presente com confetes foi escolhido por combinar com o tema e não dar pistas. Uma roleta com os nomes
  do grupo foi descartada: mostraria pessoas que não são o resultado e confundiria.
- As cores seguem a paleta da feature 005 (branco, vermelho e dourado, sem verde).
- A animação toca em todo "Revelar", não só no primeiro; lembrar que a pessoa já revelou exigiria guardar
  essa informação.
- Grupos finalizados têm a mesma revelação.
- Regras do sorteio, textos dos botões e dados obtidos do servidor não mudam.
- Fora do escopo: som, vibração, compartilhar o resultado, escolher entre animações, botão para pular e
  animação para o organizador ao sortear.
