import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState, type MouseEvent } from 'react';
import { getDependentsSecretFriends } from '../../api/dependents';
import type { DependentSecretFriend, MyDependent } from '../../api/groups';
import { errorMessage } from '../../lib/errors';
import { formatGiftValue } from '../../lib/giftValue';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';
import { useMediaQuery } from '../../hooks/useMediaQuery';
import { useReveal } from '../../hooks/useReveal';
import { isRepeatedClick } from './SecretFriendCard';
import { SecretReveal } from './SecretReveal';
import { WishlistView } from './WishlistView';

export function dependentsSecretFriendsKey(groupId: string) {
  return ['dependents-secret-friends', groupId] as const;
}

/**
 * Um cartão "Amigo secreto de Lucas" para cada dependente do usuário da sessão (US2 da 004). Cada cartão tem o
 * próprio Revelar/Ocultar; os resultados vêm de uma rota sem id (research R38), buscada no primeiro "Revelar" e
 * descartada da memória quando todos os cartões ficam ocultos. Nada vai para localStorage ou sessionStorage.
 */
export function DependentSecretFriendCards({
  groupId,
  dependents,
  giftValue = null,
}: {
  groupId: string;
  dependents: MyDependent[];
  giftValue?: number | null;
}) {
  const queryClient = useQueryClient();
  const [revealed, setRevealed] = useState<ReadonlySet<string>>(new Set());
  const results = useQuery({
    queryKey: dependentsSecretFriendsKey(groupId),
    queryFn: ({ signal }) => getDependentsSecretFriends(groupId, signal),
    enabled: revealed.size > 0,
    gcTime: 0,
    staleTime: 0,
    retry: false,
    refetchOnWindowFocus: false,
    // Uma busca nova com o nome na tela pareceria outra revelação (feature 008, R97)
    refetchOnReconnect: false,
    // Sem internet, falha com a mensagem em vez de balançar até a conexão voltar (FR-014)
    networkMode: 'always',
  });

  if (dependents.length === 0) return null;

  const resultOf = (dependentId: string) =>
    results.data?.find((item) => item.dependentId === dependentId);

  /** A busca falhou ou, por algum motivo, veio sem este dependente: nada mais vai chegar. */
  const failedFor = (dependentId: string) =>
    revealed.has(dependentId) &&
    !results.isFetching &&
    (results.isError || (results.isSuccess && !resultOf(dependentId)));

  function reveal(dependentId: string) {
    if (failedFor(dependentId)) {
      void results.refetch();
      return;
    }
    setRevealed((current) => new Set(current).add(dependentId));
  }

  function hide(dependentId: string) {
    const next = new Set(revealed);
    next.delete(dependentId);
    setRevealed(next);
    if (next.size === 0) {
      queryClient.removeQueries({ queryKey: dependentsSecretFriendsKey(groupId) });
    }
  }

  return (
    <>
      {dependents.map((dependent) => (
        <DependentSecretFriendCard
          key={dependent.id}
          name={dependent.name}
          giftValue={giftValue}
          revealed={revealed.has(dependent.id)}
          error={failedFor(dependent.id) ? errorMessage(results.error) : null}
          result={
            revealed.has(dependent.id) && results.isSuccess ? resultOf(dependent.id) : undefined
          }
          onReveal={() => reveal(dependent.id)}
          onHide={() => hide(dependent.id)}
        />
      ))}
    </>
  );
}

interface DependentSecretFriendCardProps {
  name: string;
  giftValue: number | null;
  revealed: boolean;
  error: string | null;
  result: DependentSecretFriend | undefined;
  onReveal: () => void;
  onHide: () => void;
}

function DependentSecretFriendCard({
  name,
  giftValue,
  revealed,
  error,
  result,
  onReveal,
  onHide,
}: DependentSecretFriendCardProps) {
  const reducedMotion = useMediaQuery('(prefers-reduced-motion: reduce)');
  const phase = useReveal({
    active: revealed && error === null,
    ready: result !== undefined,
    reducedMotion,
  });
  // Só depois de o presente abrir: a resposta de outro cartão pode já ter trazido este nome
  const friend = phase === 'opening' || phase === 'shown' ? result?.secretFriend : undefined;

  function toggle(event: MouseEvent) {
    if (isRepeatedClick(event)) return;
    if (friend) onHide();
    else onReveal();
  }

  return (
    <Card highlight className="text-center">
      <h2 className="text-lg font-semibold break-words text-text">Amigo secreto de {name}</h2>
      <SecretReveal
        phase={phase}
        reducedMotion={reducedMotion}
        name={result?.secretFriend.name}
        announcement={`${name} tirou`}
      />
      {friend && giftValue != null && (
        <p className="mb-2 text-sm text-text-muted">
          Valor do presente:{' '}
          <span className="font-medium text-text">{formatGiftValue(giftValue)}</span>
        </p>
      )}
      {friend && (
        <WishlistView
          wishlist={friend.wishlist ?? []}
          updatedAt={friend.wishlistUpdatedAt ?? null}
        />
      )}
      {error && (
        <p role="alert" className="mb-4 text-danger">
          {error}
        </p>
      )}
      {/* Um botão só, para o foco do teclado ficar nele (R95) */}
      <Button
        variant={friend ? 'secondary' : 'primary'}
        fullWidth
        loading={phase === 'suspense'}
        keepFocus
        aria-label={`${friend ? 'Ocultar' : 'Revelar'} o amigo secreto de ${name}`}
        onClick={toggle}
      >
        {friend ? 'Ocultar' : 'Revelar'}
      </Button>
      <p className="mt-3 text-sm text-text-muted">Só você vê quem {name} tirou.</p>
    </Card>
  );
}
