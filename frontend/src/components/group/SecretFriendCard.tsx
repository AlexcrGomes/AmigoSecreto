import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState, type MouseEvent } from 'react';
import { getMySecretFriend } from '../../api/groups';
import { errorMessage } from '../../lib/errors';
import { formatGiftValue } from '../../lib/giftValue';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { useMediaQuery } from '../../hooks/useMediaQuery';
import { useReveal } from '../../hooks/useReveal';
import { SecretReveal } from './SecretReveal';
import { WishlistView } from './WishlistView';

/** O segundo clique de um duplo clique não desfaz o primeiro (feature 008, R95). */
export function isRepeatedClick(event: MouseEvent): boolean {
  return event.detail > 1;
}

export function secretFriendKey(groupId: string) {
  return ['secret-friend', groupId] as const;
}

/**
 * "Seu amigo secreto" (FR-028 a FR-031): o nome — e, na feature 003, a lista de desejos da pessoa — fica oculto
 * até tocar em "Revelar" e some de novo em
 * "Ocultar". Nunca vai para cache persistente, localStorage ou sessionStorage — e é descartado da
 * memória ao ocultar.
 */
export function SecretFriendCard({
  groupId,
  giftValue = null,
}: {
  groupId: string;
  /** Valor do presente do grupo, mostrado junto da lista (feature 003, FR-021). */
  giftValue?: number | null;
}) {
  const queryClient = useQueryClient();
  const [revealed, setRevealed] = useState(false);
  const friend = useQuery({
    queryKey: secretFriendKey(groupId),
    queryFn: ({ signal }) => getMySecretFriend(groupId, signal),
    enabled: revealed,
    gcTime: 0,
    staleTime: 0,
    retry: false,
    refetchOnWindowFocus: false,
    // Uma busca nova com o nome na tela pareceria outra revelação (feature 008, R97)
    refetchOnReconnect: false,
    // Sem internet, falha com a mensagem em vez de balançar até a conexão voltar (FR-014)
    networkMode: 'always',
  });

  const reducedMotion = useMediaQuery('(prefers-reduced-motion: reduce)');
  const failed = friend.isError && !friend.isFetching;
  const phase = useReveal({
    active: revealed && !failed,
    ready: friend.isSuccess,
    reducedMotion,
  });
  const result = phase === 'opening' || phase === 'shown' ? friend.data : undefined;

  function toggle(event: MouseEvent) {
    if (isRepeatedClick(event)) return;
    if (result) hide();
    else if (revealed) void friend.refetch();
    else setRevealed(true);
  }

  function hide() {
    setRevealed(false);
    queryClient.removeQueries({ queryKey: secretFriendKey(groupId) });
  }

  return (
    <Card highlight className="text-center">
      <h2 className="text-lg font-semibold text-text">Seu amigo secreto</h2>
      <SecretReveal
        phase={phase}
        reducedMotion={reducedMotion}
        name={friend.data?.name}
        announcement="Seu amigo secreto é"
      />
      {result && giftValue != null && (
        <p className="mb-2 text-sm text-text-muted">
          Valor do presente:{' '}
          <span className="font-medium text-text">{formatGiftValue(giftValue)}</span>
        </p>
      )}
      {result && (
        <WishlistView
          wishlist={result.wishlist ?? []}
          updatedAt={result.wishlistUpdatedAt ?? null}
        />
      )}
      {revealed && failed && (
        <p role="alert" className="mb-4 text-danger">
          {errorMessage(friend.error)}
        </p>
      )}
      {/* Um botão só, para o foco do teclado ficar nele (R95) */}
      <Button
        variant={result ? 'secondary' : 'primary'}
        fullWidth
        loading={phase === 'suspense'}
        keepFocus
        onClick={toggle}
      >
        {result ? 'Ocultar' : 'Revelar'}
      </Button>
      <p className="mt-3 text-sm text-text-muted">Só você vê este nome.</p>
    </Card>
  );
}
