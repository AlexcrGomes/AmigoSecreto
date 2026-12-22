# Contrato: conteúdo dos avisos — feature 007

Nenhum canal traz quem tirou quem, quem saiu ou itens de listas (FR-007). Os eventos SSE não mudam.

## Notificação no aparelho

Conteúdo cifrado, entregue ao `sw.js`:

```json
{ "id": "<uuid do aviso>", "title": "Natal da Família", "body": "O sorteio foi realizado! Abra o grupo para ver quem você tirou.", "url": "/grupos/<uuid>" }
```

- `title` é o nome do grupo; `id` vira a `tag`, então o mesmo aviso nunca aparece duas vezes.
- Conteúdo ausente ou inválido: mostra "Amigo Secreto — Há novidades em um grupo seu." e abre `/`. O
  service worker sempre mostra algo, como os navegadores exigem.
- Toque: fecha o aviso e abre `url`, aceita apenas se for caminho interno; senão abre `/`.

## E-mail (texto simples)

| Tipo | Assunto |
|------|---------|
| `DRAWN` | O sorteio foi realizado — Amigo Secreto |
| `DRAW_UNDONE` | O sorteio foi desfeito — Amigo Secreto |
| `FINISHED` | Um grupo foi finalizado — Amigo Secreto |

```text
Olá, {nome}!

Grupo: {nome do grupo}
{texto do tipo, research R80}

Abrir o grupo: {APP_PUBLIC_URL}/grupos/{id}

Para não receber estes avisos, acesse {APP_PUBLIC_URL}/avisos
```
