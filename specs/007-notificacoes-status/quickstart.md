# Quickstart: validar as notificações de status

Contratos: [API](contracts/openapi.yaml), [conteúdo](contracts/notifications.md), [telas](contracts/ui-routes.md).

## Preparação

1. Gere as chaves uma vez (no WSL) e copie a saída para o `.env`:

   ```bash
   openssl ecparam -genkey -name prime256v1 -noout | openssl pkcs8 -topk8 -nocrypt -outform DER -out vapid.der
   echo "VAPID_PRIVATE_KEY=$(base64 -w0 vapid.der)"
   echo "VAPID_PUBLIC_KEY=$(openssl pkey -inform DER -in vapid.der -pubout -outform DER | base64 -w0)"
   rm vapid.der
   ```

2. Configure o Mailpit no `.env` (instruções no `compose.yaml`) e defina
   `VAPID_SUBJECT=mailto:<seu contato>`.
3. `docker compose --profile mail-dev up -d --build`. App em `http://localhost:8080`, e-mails em
   `http://localhost:8025`.

`localhost` vale como endereço seguro no computador. Celular exige HTTPS: use o ambiente publicado.

## Roteiro

Grupo com Ana (organizadora), Bruno (com o dependente Lucas) e Carla, todos confirmados.

| # | Ação | Esperado |
|---|------|----------|
| 1 | Ana sorteia, ninguém ativou avisos | e-mail para Bruno (um só) e Carla; nenhum para Ana; nenhum nome sorteado |
| 2 | Abrir o link do e-mail sem sessão | login e, depois, o grupo |
| 3 | Bruno ativa em `/avisos` e fecha a página; saída de Lucas é pedida e aprovada | Bruno recebe a notificação e **não** o e-mail; Carla recebe o e-mail |
| 4 | Tocar na notificação | abre o grupo |
| 5 | Carla desliga os e-mails; Ana sorteia de novo | Carla não recebe nada; "Esqueci minha senha" ainda chega |
| 6 | Bruno sai da conta; o grupo muda de status | nenhum aviso naquele navegador; e-mail para Bruno |
| 7 | Parar o Mailpit e provocar uma mudança | a mudança conclui; o e-mail sai após religar, dentro das tentativas |
| 8 | Subir sem `VAPID_*` | app sobe; `/avisos` só mostra o e-mail |

Repita 3 e 4 em um Android e em um iPhone (16.4+) com o app instalado, no ambiente HTTPS.

## Testes automáticos

Backend: `mvn verify` em container. Frontend: `npm run lint`, `npm run format:check`, `npm run test:coverage`
e `npm run build`.
