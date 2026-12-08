# Publicação no servidor-apps

O Amigo Secreto roda no **`servidor-apps`**, o servidor Amazon Lightsail compartilhado com o
Habits ([repositório](https://github.com/AlexcrGomes/servidor-apps)). Fica em
**`https://amigo.<nome>.duckdns.org`**, onde `<nome>` é o domínio DuckDNS do servidor
(`grep APPS_DOMAIN /opt/servidor-apps/.env` no servidor), e é publicado pelo **GitHub Actions**
a cada merge na `main`.

```
navegador ──HTTPS──► Caddy do servidor-apps (80/443) ──amigo.<nome>…──► frontend (amigo-web:8080) ──/api──► backend ──► db
GitHub (merge na main) ──► Actions ──SSH──► scripts/deploy.sh no servidor
```

- Conta AWS, Lightsail, IP estático, firewall, DuckDNS e o proxy (Caddy) são do repositório
  **servidor-apps**. Aqui só entram o compose de produção e o deploy.
- [`compose.prod.yaml`](../compose.prod.yaml): junto com o `compose.yaml`, tira a porta publicada
  do frontend e o liga à rede externa `proxy` com o apelido `amigo-web`.
- [`scripts/deploy.sh`](../scripts/deploy.sh): atualiza o código, constrói backend e frontend
  (um de cada vez, por causa dos 2 GB de RAM), sobe os contêineres e espera o app responder.
  **Nunca** usa `down -v`: o volume `pgdata` guarda os dados dos usuários.
- [`.github/workflows/deploy.yml`](../.github/workflows/deploy.yml): SSH como usuário `deploy`.

> ⚠️ **Sem backup.** O servidor não tem backup e o plano gratuito da AWS acaba. Guarde a
> `DRAW_ENCRYPTION_KEY` e a senha do banco num gerenciador de senhas, **separadas** de qualquer
> cópia do banco: sem a chave os pares sorteados ficam ilegíveis para sempre.

## 1. Subdomínio (no repositório servidor-apps)

Não há nada a criar no DuckDNS: todo subdomínio do seu nome já aponta para o IP do servidor.
Acrescente o bloco do app em `caddy/Caddyfile`, faça push na `main` e, no servidor:

```bash
ssh servidor-apps
sudo -u deploy bash /opt/servidor-apps/scripts/atualizar.sh
nslookup amigo.<nome>.duckdns.org     # deve responder com o IP estático
```

## 2. Código e `.env` no servidor

```bash
sudo install -d -o deploy -g deploy /opt/amigosecreto
sudo -u deploy git clone https://github.com/AlexcrGomes/AmigoSecreto.git /opt/amigosecreto
sudo -u deploy bash -c 'cd /opt/amigosecreto && cp .env.example .env && chmod 600 .env'
sudo -u deploy nano /opt/amigosecreto/.env
```

| Variável | Valor em produção |
|----------|-------------------|
| `POSTGRES_PASSWORD` | `openssl rand -base64 24` |
| `DRAW_ENCRYPTION_KEY` | `openssl rand -base64 32` |
| `COOKIE_SECURE` | `true` |
| `AMIGO_DOMAIN` | `amigo.<nome>.duckdns.org` |

| `APP_PUBLIC_URL` | `https://amigo.<nome>.duckdns.org` (vai no link do e-mail) |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | conta SMTP (ver "E-mail" abaixo) |

`APP_PORT` não importa em produção (nenhuma porta é publicada). O `.env` existe **só** no servidor.

### E-mail (recuperação de senha)

O "Esqueci minha senha" envia um link por e-mail, então produção precisa de uma conta SMTP (qualquer
provedor que aceite SMTP com STARTTLS na porta 587). Sem `MAIL_HOST` o backend só avisa no log (o link nunca é
registrado) e **ninguém recebe o link**: a recuperação não funciona. `MAIL_FROM` é obrigatório quando
`MAIL_HOST` está definido. `APP_SUPPORT_CONTACT` (opcional) aparece no aviso de senha alterada; se vazio,
usa `MAIL_FROM`. O e-mail contém só o link (nunca a senha), e o link vale 30 minutos e uma vez só.

## 3. Primeiro deploy (manual, no servidor)

```bash
free -h    # confira a memória livre antes: o servidor tem 2 GB para todos os apps
sudo -u deploy bash /opt/amigosecreto/scripts/deploy.sh
```

A primeira vez demora (compila o Java e o React). No fim deve aparecer **"Publicado com
sucesso"**. Abra `https://amigo.<nome>.duckdns.org`, crie uma conta e confira o login e o tempo real.

## 4. Publicação automática (GitHub)

Chave de deploy exclusiva, sem senha, no seu PC (Git Bash; no PowerShell use `-N '""'`):

```bash
ssh-keygen -t ed25519 -C "amigo-deploy" -N "" -f ~/.ssh/amigo_deploy
```

Registre a **pública** no servidor (o script só acrescenta, sem apagar a do Habits):

```bash
ssh servidor-apps
curl -fsSLO https://raw.githubusercontent.com/AlexcrGomes/servidor-apps/main/scripts/server-setup.sh
sudo bash server-setup.sh "<conteúdo de ~/.ssh/amigo_deploy.pub>"
```

No GitHub: *Settings → Secrets and variables → Actions → New repository secret*:

| Secret | Valor |
|--------|-------|
| `DEPLOY_HOST` | o IP estático do servidor |
| `DEPLOY_SSH_KEY` | conteúdo de `~/.ssh/amigo_deploy` (a **privada**) |
| `DEPLOY_KNOWN_HOSTS` | saída de `ssh-keyscan -t ed25519 <o mesmo valor de DEPLOY_HOST>` |

O `<host>` da linha do `known_hosts` precisa ser exatamente o valor de `DEPLOY_HOST`, senão o
deploy falha com "Host key verification failed".

A partir daí, cada merge na `main` roda o workflow **Publicação** (o PR já passou pelo CI, pela
varredura de segurança e pela aprovação manual). Para publicar sem merge: *Actions → Publicação →
Run workflow*. Se algo falhar, o GitHub avisa por e-mail e a versão anterior continua no ar.

## Operação

```bash
ssh servidor-apps
cd /opt/amigosecreto
docker compose -f compose.yaml -f compose.prod.yaml ps
docker compose -f compose.yaml -f compose.prod.yaml logs -f --tail 100 backend
```

**Nunca** rode `docker compose down -v`: o `-v` apaga o banco.
