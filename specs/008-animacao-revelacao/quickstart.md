# Quickstart: validar a animação da revelação

Comportamento esperado: [contrato](contracts/ui-reveal.md) e [fases](data-model.md).

## Testes automáticos

Em `frontend/`, com Node 24 (ou em contêiner): `npm ci`, `npm run lint`, `npm run format:check`,
`npm run test:coverage` e `npm run build` (inclui o `tsc`).

## No navegador

Vite com a API simulada e dados fictícios, fora das portas 8080 e 8081. Grupo sorteado: Ana tirou Carla; o
dependente Lucas tirou Davi.

| # | Ação | Esperado |
|---|------|----------|
| 1 | Revelar em 360, 768 e 1280 px | presente, confetes e nome; sem rolagem horizontal |
| 2 | Cronometrar | nome em até 2 s, tudo parado em até 4 s |
| 3 | Revelar o de Lucas | só aquele cartão anima |
| 4 | Examinar a página antes e durante o suspense | nenhum nome sorteado |
| 5 | Só teclado: Enter em "Revelar" e depois em "Ocultar" | foco fica no botão |
| 6 | "Reduzir movimento" | nome direto, sem presente nem confetes |
| 7 | Resposta com 5 s de atraso | presente balança até chegar e abre em seguida |
| 8 | Resposta com erro e nova tentativa | mensagem, nome oculto; depois revela |
| 9 | Trocar de aba do grupo e voltar | nome parado, sem repetir |
| 10 | Nome com 60 letras, sem espaços | quebra em linhas dentro do cartão |

Repetir 1 com a CSP do `nginx.conf` ativa. Leitor de tela (NVDA ou VoiceOver): conferência manual do
usuário; aqui só se verifica a árvore de acessibilidade.
