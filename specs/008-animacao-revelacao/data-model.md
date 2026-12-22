# Data Model: Animação divertida ao revelar o amigo secreto

Nenhuma entidade, tabela ou campo de API novo. Só existe estado de tela, em memória e por cartão.

## Fase da revelação

| Fase | Nome na página | Presente e confetes | Botão |
|------|----------------|---------------------|-------|
| `hidden` | não | não | "Revelar" |
| `suspense` | não | presente balançando | "Revelar", ocupado |
| `opening` | sim | presente abrindo e confetes | "Ocultar" |
| `shown` | sim | não | "Ocultar" |

## Transições

| De | Evento | Para |
|----|--------|------|
| `hidden` | "Revelar" | `suspense` |
| `suspense` | mínimo cumprido e resultado disponível | `opening` |
| `suspense` | falha na busca | `hidden`, com a mensagem |
| `opening` | fim do tempo | `shown` |
| `opening`, `shown` | "Ocultar" | `hidden` |
| qualquer | sorteio desfeito ou saída da tela | desmontado |

Com "reduzir movimento": `suspense` não tem mínimo nem presente (mostra o indicador de carregamento) e segue
direto para `shown`.
