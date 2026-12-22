# Research: Animação divertida ao revelar o amigo secreto

A numeração continua a da 007 (até R90, em outra branch).

## R91. CSS e React, sem biblioteca

**Decision**: `@keyframes` em `index.css` e componentes React.

**Rationale**: são poucos movimentos e de duração fixa; o CSS respeita a CSP e já é desligado pela regra
global de "reduzir movimento".

**Alternatives considered**: Motion e canvas-confetti (dependências para um único efeito); GIF ou vídeo
(pesado e sem controle de fase).

## R92. Fases controladas por temporizador

**Decision**: `useReveal` percorre `hidden → suspense → opening → shown`:

| Fase | Duração | Sai quando |
|------|---------|------------|
| `suspense` | mínimo de 900 ms | o mínimo passou **e** o resultado chegou |
| `opening` | 1.800 ms | o tempo passou |
| `shown` | até "Ocultar" | — |

O nome entra no começo de `opening` e fica legível em cerca de 400 ms: 1,3 s após o toque, com fim em 2,7 s.
Resultado atrasado abre logo ao chegar. Falha volta a `hidden`.

**Rationale**: `animationend` não dispara com a aba escondida ou sem suporte a animação, e o cartão ficaria
preso (FR-015). Os temporizadores são limpos ao ocultar e ao desmontar.

As classes de animação só existem em `suspense` e `opening`. No celular, a aba "Resumo" sai com `hidden`, e
o navegador reinicia animações CSS quando ela volta; em `shown` não há nada para reiniciar (FR-005).

## R93. O desenho

**Decision**: presente em SVG (caixa e tampa separadas) nas cores vermelha e dourada; 16 confetes com
posição, cor e atraso fixos por `:nth-child`. O palco tem altura mínima
fixa de 7rem; os enfeites ficam numa camada própria, que vai até as bordas laterais e o topo do cartão, corta
o excesso e não recebe toques.

**Rationale**: posições fixas não dependem do nome (FR-008) e tornam o resultado repetível; o corte evita a
rolagem horizontal; a altura fixa evita que o botão pule entre pontos, presente e nome. O cartão oculto fica
cerca de 4rem mais alto que hoje.

Só `transform` e `opacity` são animados. Sem piscadas (FR-006).

## R94. Nome uma vez só, e anunciado

**Decision**: a região `aria-live="polite"` fica sempre montada e vazia. Em `opening` ela recebe o próprio
parágrafo do nome, com um prefixo só para leitor de tela: "Seu amigo secreto é" ou "Lucas tirou". Presente
e confetes ficam em `aria-hidden`.

**Rationale**: uma região criada já com texto pode não ser anunciada. Usar o mesmo parágrafo evita uma
segunda cópia do nome na página. O carregamento continua com o `role="status"` "Revelando".

## R95. Foco no botão

**Decision**: durante a espera, o botão usa `aria-disabled` e `aria-busy` e ignora toques, em vez de
`disabled`. O `Button` ganha a opção `keepFocus` para isso; os demais usos de `loading` não mudam.
"Revelar" e "Ocultar" são o mesmo elemento da página, então o foco permanece. O segundo clique de um duplo
clique é ignorado.

**Rationale**: o navegador tira o foco de um botão que fica `disabled`, e quem usa teclado volta ao começo
da página (FR-012).

## R96. Reduzir movimento

**Decision**: com a preferência ativa, `useReveal` vai de `hidden` a `shown` assim que o resultado chega,
sem suspense mínimo, e o presente e os confetes nem são montados. Enquanto espera, aparece o indicador de
carregamento de hoje. Se a preferência mudar no meio, vale na hora.

## R97. Dados e novas buscas

**Decision**: as consultas continuam com `gcTime: 0` e `staleTime: 0`, e ganham `refetchOnReconnect: false`.
A tela passa a decidir pela fase, não por `isFetching`. Cada "Revelar", inclusive após erro, inicia uma nova
tentativa e esconde a mensagem anterior.

**Rationale**: hoje uma reconexão refaz a busca e troca o nome pelo indicador; com a animação, isso pareceria
uma nova revelação. Cada dependente tem a própria fase, embora a resposta seja compartilhada.

Dois casos que prenderiam o presente balançando viram erro com nova tentativa: sem internet
(`networkMode: 'always'`, para falhar em vez de esperar a conexão) e resposta sem o dependente pedido.

## R98. Sorteio desfeito

**Decision**: nada novo. O `draw-undone` já descarta a consulta e recria os cartões pela `key`
(`drawGeneration`), o que desmonta o hook e limpa os temporizadores. Um teste cobre o evento no meio do
suspense.

## R99. Testes

**Decision**: relógio falso para fases e prazos. Os testes atuais que não tratam de animação usam "reduzir
movimento" e continuam verificando o comportamento sem esperar o suspense. Movimento, foco real, larguras e
CSP são conferidos no navegador, porque o jsdom não os reproduz.
