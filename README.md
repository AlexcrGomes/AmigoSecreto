# Amigo Secreto

Sistema web de amigo secreto, feito para o celular. Cada pessoa cria a sua conta, o organizador
cria um grupo com a descrição, a data e o local do evento e compartilha um código, e os
participantes entram com esse código. Cada participante confirma que vai participar; quando
todos confirmaram, o organizador faz o sorteio, e todos são avisados ao mesmo tempo. Cada um vê
**só** quem ele mesmo tirou: ninguém, nem o organizador, consegue ver o par de outra pessoa.

- **Detalhes do evento**: descrição, data, horário (opcional) e local, sempre no horário de
  Brasília. Mudar a data, o horário ou o local antes do sorteio pede uma nova confirmação de todos.
- **Confirmação**: o sorteio só é liberado com pelo menos 3 participantes, todos confirmados, e o
  evento ainda por vir.
- **Sorteio justo**: feito no servidor, com gerador criptográfico. Se alguém tirar a si mesmo (ou um
  responsável e um dependente seu se tirarem), o sorteio inteiro é refeito automaticamente. O sorteio é definitivo, com uma única exceção: se um
  participante pedir para sair e o organizador aprovar, os pares são apagados e o organizador
  sorteia de novo entre quem ficou. Quem saiu não pode voltar.
- **Grupo finalizado**: depois do evento, o grupo sorteado vira *finalizado* sozinho, aparece em
  uma seção própria e fica somente para leitura; cada um ainda pode rever quem tirou.
- **Lista de desejos**: em cada grupo, cada participante sugere até 5 presentes (descrição e link
  opcional). Só ele e quem o tirar no sorteio veem a lista — ela aparece junto do nome revelado,
  nunca para o organizador nem para os outros. Os links abrem fora do sistema, com aviso.
- **Valor do presente**: o organizador pode informar quanto cada um gasta, em média; todos veem, e o
  valor fica fixo depois do sorteio.
- **Participantes dependentes**: quem não tem e-mail (uma criança, por exemplo) participa pelo
  responsável, um participante com conta que adiciona o dependente ao grupo só com o nome (até 5
  por responsável). O dependente entra no sorteio como qualquer um, confirma junto com o responsável
  e sai junto com ele. Só o responsável vê quem o dependente tirou — nem o organizador — e cuida da
  lista de desejos e do pedido de saída dele. Responsável e dependente nunca se tiram; se o grupo não
  tiver sorteio possível com essas regras, o organizador vê o motivo antes de tentar.
- **Sigilo**: os pares ficam cifrados no banco (AES-256-GCM) e as rotas que devolvem um amigo
  secreto respondem sempre para o usuário logado — o dele e o dos dependentes dele, sem receber
  nenhum id.
- **Tempo real**: participantes, confirmações, sorteio e finalização aparecem sem recarregar a
  página.
- **Visual**: estilo de vidro ("Liquid Glass", como no iOS 26), em branco e vermelho com detalhes
  dourados, sempre claro. Dois desenhos: no celular, barra de abas embaixo e a tela do grupo em
  abas (Resumo, Pessoas, Desejos); no tablet, iPad e computador (a partir de 768px), menu lateral e
  a tela do grupo em duas colunas. Respeita "reduzir transparência" e "reduzir movimento" do
  aparelho, com contraste WCAG AA.

## Tecnologias

| Parte | Stack |
|-------|-------|
| Backend | Java 25, Spring Boot 4.1 (Web MVC, Security, Data JPA, Session JDBC), Flyway, Bucket4j |
| Banco | PostgreSQL 18 |
| Frontend | React 19, Vite 8, TypeScript 6, Tailwind CSS 4, [Glisse](https://glisse.kelvinzhang.ca/) 0.6 (componentes de vidro), TanStack Query, React Router |
| Testes | JUnit 5, Mockito, Testcontainers, JaCoCo; Vitest, Testing Library, MSW |
| Entrega | Docker Compose (nginx + backend + banco), GitHub Actions (CI e varreduras de segurança) |

## Como subir

Só é preciso **Git e Docker**. Nesta máquina o Docker roda no **WSL**: os comandos abaixo são
executados num terminal WSL, na pasta do projeto. O passo a passo completo, com o roteiro de
validação, está no [quickstart](specs/001-amigo-secreto-sorteio/quickstart.md).

```bash
cp .env.example .env
```

Preencha o `.env` (ele nunca é versionado):

| Variável | O que é |
|----------|---------|
| `POSTGRES_PASSWORD` | senha do banco (`openssl rand -base64 24`) |
| `DRAW_ENCRYPTION_KEY` | chave AES-256 dos pares do sorteio: 32 bytes em Base64 (`openssl rand -base64 32`). **Sem ela o backend não sobe** |
| `APP_PORT` | porta publicada do app (padrão `8080`) |
| `COOKIE_SECURE` | `false` em ambiente local via http; `true` em produção (https) |

```bash
docker compose up -d --build
```

Abra `http://localhost:8080` (no celular, na mesma rede: `http://<ip-da-máquina>:8080`).

> ⚠️ **Backup da chave**: guarde uma cópia da `DRAW_ENCRYPTION_KEY` em lugar seguro, **separada**
> dos backups do banco, e mantenha os backups do banco só pelo tempo necessário. Sem a chave
> original, os pares sorteados ficam ilegíveis para sempre — inclusive para quem administra o
> sistema. Separar a chave dos backups impede que um backup antigo recupere um sorteio desfeito
> por uma saída aprovada (constituição v1.2.1, Princípio II).

Em produção, sirva o app por **HTTPS** (proxy com TLS na frente do nginx) e use `COOKIE_SECURE=true`.

## Recuperação de senha

A tela de login tem o link "Esqueci minha senha": a pessoa informa o e-mail e recebe um link que vale
30 minutos e só uma vez. Para o link chegar é preciso configurar o e-mail (`MAIL_*` e `APP_PUBLIC_URL`
no `.env`, ver [docs/deploy.md](docs/deploy.md)). Sem `MAIL_HOST` nenhum e-mail sai (o backend só avisa no log; o link nunca é registrado).
Para ver as mensagens em desenvolvimento, suba a caixa local:

```bash
docker compose --profile mail-dev up -d --build   # com MAIL_HOST=mailpit, MAIL_PORT=1025, MAIL_STARTTLS=false
```

As mensagens ficam em http://localhost:8025 (só no seu computador).

## Publicação

Em produção o app roda no servidor compartilhado `servidor-apps` (Lightsail, proxy Caddy com
HTTPS, domínio DuckDNS), com publicação automática a cada merge na `main`. Passo a passo em
[docs/deploy.md](docs/deploy.md).

## Como rodar os testes

Tudo em containers, sem JDK nem Node na máquina:

```bash
docker run --rm --network host -v /var/run/docker.sock:/var/run/docker.sock -v "$PWD":/repo -v "$HOME/.m2":/root/.m2 -w /repo/backend maven:3.10.0-eclipse-temurin-25 mvn -B verify
```

```bash
docker run --rm -v "$PWD/frontend":/app -w /app node:24.22.3-alpine3.24 sh -c "npm ci && npm run lint && npm run format:check && npm run test:coverage"
```

O build falha com cobertura de linhas abaixo de 80% (JaCoCo no backend, Vitest no frontend).

## Estrutura

```text
backend/    API Spring Boot (auth, group, draw, exitrequest, wishlist, events) + migrações Flyway
frontend/   SPA React servida pelo nginx, que também faz proxy de /api
db/         imagem do PostgreSQL com correções de segurança
specs/      especificação, plano, contratos e tarefas (SDD)
.github/    CI, varreduras de segurança, Dependabot e template de PR
```

## Como o projeto é desenvolvido (SDD)

O projeto segue *Spec-Driven Development* com o [GitHub Spec Kit](https://github.com/github/spec-kit):
a [constituição](.specify/memory/constitution.md) define os princípios inegociáveis (sigilo,
sorteio justo, testes, segurança), e cada funcionalidade passa por especificação → plano →
tarefas → implementação, em `specs/<NNN-nome>/`. As funcionalidades estão em
[specs/001-amigo-secreto-sorteio](specs/001-amigo-secreto-sorteio/) (contas, grupos e sorteio) e
[specs/002-grupo-evento-confirmacao](specs/002-grupo-evento-confirmacao/) (detalhes do evento,
confirmação, grupo finalizado e saída depois do sorteio),
[specs/003-lista-desejos](specs/003-lista-desejos/) (lista de desejos e valor do presente) e
[specs/004-participantes-dependentes](specs/004-participantes-dependentes/) (participantes sem conta,
pelo responsável).

Toda mudança entra na `main` por Pull Request, com CI e varreduras verdes e aprovação manual — veja o
[CONTRIBUTING.md](CONTRIBUTING.md).
