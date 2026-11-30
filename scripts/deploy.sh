#!/usr/bin/env bash
# Publica a versão atual da main no servidor compartilhado. Roda NO SERVIDOR, como o usuário
# deploy. Chamado pelo GitHub Actions por SSH; também pode ser rodado à mão.
# Só mexe nos contêineres do Amigo Secreto: o proxy (servidor-apps) e os outros apps não são tocados.
# Nunca usa "down -v": o volume pgdata (dados dos usuários) só é removido manualmente.
set -euo pipefail

app_dir="${AMIGO_APP_DIR:-/opt/amigosecreto}"
cd "$app_dir"

if [[ ! -f .env ]]; then
  echo "Arquivo .env não encontrado em $app_dir (veja docs/deploy.md)." >&2
  exit 1
fi
domain="$(grep -E '^AMIGO_DOMAIN=' .env | cut -d= -f2-)"
if [[ -z "$domain" ]]; then
  echo "AMIGO_DOMAIN vazio no .env (ex.: amigo.nome.duckdns.org)." >&2
  exit 1
fi
if ! docker network inspect proxy >/dev/null 2>&1; then
  echo "Rede Docker 'proxy' não encontrada: prepare o servidor pelo repositório servidor-apps." >&2
  exit 1
fi

echo "==> Atualizando o código"
git fetch --quiet origin main
git reset --quiet --hard origin/main
git log --oneline -1

compose=(docker compose -f compose.yaml -f compose.prod.yaml)

# Um build de cada vez: com 2 GB de RAM compartilhados com outros apps, Maven e Vite juntos
# (com o app no ar) podem esgotar a memória. A versão antiga continua no ar até a troca.
echo "==> Construindo o backend"
"${compose[@]}" build backend
echo "==> Construindo o frontend"
"${compose[@]}" build frontend

echo "==> Subindo os contêineres"
"${compose[@]}" up -d --remove-orphans

echo "==> Aguardando o app responder em https://$domain"
for _ in $(seq 1 36); do
  # /api/v1/auth/csrf é público: 200 significa que proxy, nginx e backend estão no ar
  status="$(curl -s -o /dev/null -w '%{http_code}' "https://$domain/api/v1/auth/csrf" || true)"
  if [[ "$status" == "200" ]]; then
    echo "==> Publicado com sucesso"
    docker image prune -f >/dev/null
    exit 0
  fi
  sleep 5
done

echo "O app não respondeu em 3 minutos (último status: $status)." >&2
"${compose[@]}" ps >&2
"${compose[@]}" logs --tail 50 backend >&2
exit 1
