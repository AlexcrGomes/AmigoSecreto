# Contrato: telas — feature 008

Vale para "Seu amigo secreto" e para cada "Amigo secreto de {dependente}", em `/grupos/:id` sorteado ou
finalizado. Substitui a transição de até 300 ms do R50 (005); o resto da 005 continua.

| Momento | O que se vê | Leitor de tela |
|---------|-------------|----------------|
| Oculto | `••••••` e "Revelar" | "Nome oculto" |
| Suspense | presente balançando | "Revelando" |
| Abertura | tampa salta, confetes, nome cresce; valor e lista abaixo | "Seu amigo secreto é Carla" ou "Lucas tirou Carla" |
| Revelado | nome parado, valor, lista e "Ocultar" | nada novo |
| Erro | `••••••`, mensagem e "Revelar" | a mensagem (alerta) |

- Nomes dos botões não mudam, inclusive "Revelar o amigo secreto de {dependente}".
- Enfeites não recebem toque nem foco e ficam dentro do cartão.
- Cores: `primary`, `gold-soft`, `accent-gold` e branco.
