import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { DependentSecretFriend, MyDependent } from '../../api/groups';
import { problem } from '../../test/groups';
import { setMediaMatcher } from '../../test/media';
import { advanceReveal, settleResponses, useFakeRevealClock } from '../../test/reveal';
import { server } from '../../test/server';
import { ToastProvider } from '../ui/Toast';
import {
  DependentSecretFriendCards,
  dependentsSecretFriendsKey,
} from './DependentSecretFriendCard';

function dependent(id: string, name: string): MyDependent {
  return {
    id,
    name,
    confirmed: true,
    wishlist: { items: [], maxItems: 5, editable: true },
    exitRequest: null,
  };
}

const LUCAS = dependent('d-1', 'Lucas');
const BIA = dependent('d-2', 'Bia');
const RESULTS: DependentSecretFriend[] = [
  {
    dependentId: 'd-1',
    dependentName: 'Lucas',
    secretFriend: {
      name: 'Carla',
      wishlist: [{ description: 'Livro', url: null }],
      wishlistUpdatedAt: null,
    },
  },
  {
    dependentId: 'd-2',
    dependentName: 'Bia',
    secretFriend: { name: 'Davi', wishlist: [], wishlistUpdatedAt: null },
  },
];

function mockResults(results: DependentSecretFriend[] = RESULTS) {
  let calls = 0;
  server.use(
    http.get('/api/v1/groups/g-1/my-dependents/secret-friends', () => {
      calls += 1;
      return HttpResponse.json(results);
    }),
  );
  return () => calls;
}

function renderCards(dependents: MyDependent[] = [LUCAS, BIA], giftValue: number | null = null) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <DependentSecretFriendCards groupId="g-1" dependents={dependents} giftValue={giftValue} />
      </ToastProvider>
    </QueryClientProvider>,
  );
  return queryClient;
}

const reducedMotion = (query: string) => query.includes('prefers-reduced-motion');

// Sem a animação, para não esperar o suspense: ela tem o próprio bloco abaixo (feature 008, R99)
describe('DependentSecretFriendCards', () => {
  beforeEach(() => setMediaMatcher(reducedMotion));
  afterEach(() => vi.restoreAllMocks());

  it('um cartão por dependente, todos ocultos e sem buscar nada', () => {
    const calls = mockResults();
    renderCards();

    expect(screen.getByRole('heading', { name: 'Amigo secreto de Lucas' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Amigo secreto de Bia' })).toBeInTheDocument();
    expect(screen.getAllByLabelText('Nome oculto')).toHaveLength(2);
    expect(screen.getByText('Só você vê quem Lucas tirou.')).toBeInTheDocument();
    expect(calls()).toBe(0);
  });

  it('revelar um cartão mostra só aquele resultado, com o valor e a lista', async () => {
    const calls = mockResults();
    renderCards([LUCAS, BIA], 80);

    await userEvent.click(screen.getByRole('button', { name: 'Revelar o amigo secreto de Lucas' }));

    expect(await screen.findByText('Carla')).toBeInTheDocument();
    expect(screen.getByText('Livro')).toBeInTheDocument();
    expect(screen.getByText(/R\$\s?80/)).toBeInTheDocument();
    expect(screen.queryByText('Davi')).not.toBeInTheDocument();
    expect(screen.getAllByLabelText('Nome oculto')).toHaveLength(1);

    await userEvent.click(screen.getByRole('button', { name: 'Revelar o amigo secreto de Bia' }));
    expect(await screen.findByText('Davi')).toBeInTheDocument();
    expect(calls()).toBe(1);
  });

  it('cartões de destaque; os nomes ocultos não estão na página (feature 005)', async () => {
    mockResults();
    renderCards();

    const heading = screen.getByRole('heading', { name: 'Amigo secreto de Lucas' });
    expect(heading.closest('.lg-glass')).not.toBeNull();

    await userEvent.click(screen.getByRole('button', { name: 'Revelar o amigo secreto de Lucas' }));

    expect(await screen.findByText('Carla')).toBeInTheDocument();
    // O resultado de Bia já veio na mesma resposta, mas continua fora da página
    expect(document.body.textContent).not.toContain('Davi');
  });

  it('com "reduzir movimento", o nome aparece sem animação', async () => {
    mockResults();
    renderCards([LUCAS]);

    await userEvent.click(screen.getByRole('button', { name: 'Revelar o amigo secreto de Lucas' }));

    expect(await screen.findByText('Carla')).not.toHaveClass('reveal-name');
    expect(screen.queryByTestId('gift')).not.toBeInTheDocument();
  });

  it('ocultar esconde o cartão; ao ocultar o último, os resultados saem da memória', async () => {
    mockResults();
    const queryClient = renderCards();

    await userEvent.click(screen.getByRole('button', { name: 'Revelar o amigo secreto de Lucas' }));
    await userEvent.click(screen.getByRole('button', { name: 'Revelar o amigo secreto de Bia' }));
    expect(await screen.findByText('Davi')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Ocultar o amigo secreto de Lucas' }));
    expect(screen.queryByText('Carla')).not.toBeInTheDocument();
    expect(screen.getByText('Davi')).toBeInTheDocument();
    expect(queryClient.getQueryData(dependentsSecretFriendsKey('g-1'))).toBeDefined();

    await userEvent.click(screen.getByRole('button', { name: 'Ocultar o amigo secreto de Bia' }));
    expect(screen.queryByText('Davi')).not.toBeInTheDocument();
    expect(queryClient.getQueryData(dependentsSecretFriendsKey('g-1'))).toBeUndefined();
  });

  it('nada vai para o armazenamento do navegador', async () => {
    mockResults();
    const local = vi.spyOn(Storage.prototype, 'setItem');
    renderCards();

    await userEvent.click(screen.getByRole('button', { name: 'Revelar o amigo secreto de Lucas' }));
    expect(await screen.findByText('Carla')).toBeInTheDocument();

    expect(local).not.toHaveBeenCalled();
  });

  it('um erro aparece no cartão e "Revelar" tenta de novo', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-dependents/secret-friends', () =>
        problem(409, 'O sorteio deste grupo ainda não foi realizado.', '/problems/group-not-drawn'),
      ),
    );
    renderCards([LUCAS]);

    await userEvent.click(screen.getByRole('button', { name: 'Revelar o amigo secreto de Lucas' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(
      'O sorteio deste grupo ainda não foi realizado.',
    );

    mockResults();
    await userEvent.click(screen.getByRole('button', { name: 'Revelar o amigo secreto de Lucas' }));
    expect(await screen.findByText('Carla')).toBeInTheDocument();
  });

  it('pelo teclado, o foco fica no botão, e o anúncio diz de quem é o resultado (US2 da 008)', async () => {
    mockResults();
    renderCards([LUCAS]);
    const button = screen.getByRole('button', { name: 'Revelar o amigo secreto de Lucas' });
    button.focus();

    await userEvent.keyboard('{Enter}');

    expect(await screen.findByRole('button', { name: 'Ocultar o amigo secreto de Lucas' })).toBe(
      button,
    );
    expect(button).toHaveFocus();
    expect(screen.getByText('Carla').closest('[aria-live="polite"]')).toHaveTextContent(
      /^Lucas tirou Carla$/,
    );
  });

  it('sem dependentes, nenhum cartão e nenhuma chamada', () => {
    const calls = mockResults();
    renderCards([]);

    expect(screen.queryByRole('heading', { name: /Amigo secreto de/ })).not.toBeInTheDocument();
    expect(calls()).toBe(0);
  });
});

describe('DependentSecretFriendCards — animação (feature 008)', () => {
  beforeEach(useFakeRevealClock);
  afterEach(() => vi.useRealTimers());

  const button = (name: string) => screen.getByRole('button', { name });
  const card = (name: string) => {
    const heading = screen.getByRole('heading', { name: `Amigo secreto de ${name}` });
    return within(heading.closest('.lg-glass') as HTMLElement);
  };

  it('só o cartão acionado anima; o outro tem o próprio suspense, mesmo com a resposta pronta', async () => {
    const calls = mockResults();
    renderCards();

    fireEvent.click(button('Revelar o amigo secreto de Lucas'));
    await settleResponses();
    expect(card('Lucas').getByTestId('gift')).toHaveClass('gift-shake');
    expect(card('Bia').queryByTestId('gift')).not.toBeInTheDocument();
    expect(document.body.innerHTML).not.toMatch(/Carla|Davi/);
    await advanceReveal(900);
    await advanceReveal(1800);
    expect(card('Lucas').getByText('Carla')).not.toHaveClass('reveal-name');

    fireEvent.click(button('Revelar o amigo secreto de Bia'));
    await settleResponses();
    await advanceReveal(899);
    expect(card('Bia').getByTestId('gift')).toHaveClass('gift-shake');
    expect(document.body.innerHTML).not.toContain('Davi');
    // Quem já estava revelado não anima de novo
    expect(card('Lucas').queryByTestId('gift')).not.toBeInTheDocument();
    expect(card('Lucas').getByText('Carla')).not.toHaveClass('reveal-name');

    await advanceReveal(1);
    expect(card('Bia').getByText('Davi')).toHaveClass('reveal-name');
    expect(calls()).toBe(1);
  });

  it('dois cartões quase juntos não se atrapalham', async () => {
    mockResults();
    renderCards();

    fireEvent.click(button('Revelar o amigo secreto de Lucas'));
    await settleResponses();
    await advanceReveal(500);
    fireEvent.click(button('Revelar o amigo secreto de Bia'));
    await advanceReveal(400);
    expect(card('Lucas').getByText('Carla')).toBeInTheDocument();
    expect(document.body.innerHTML).not.toContain('Davi');

    fireEvent.click(button('Ocultar o amigo secreto de Lucas'));
    await advanceReveal(500);
    expect(document.body.innerHTML).not.toContain('Carla');
    expect(card('Bia').getByText('Davi')).toBeInTheDocument();
  });

  it('um erro para a animação só nos cartões acionados, e tentar de novo refaz o suspense', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-dependents/secret-friends', () =>
        problem(500, 'Falha no servidor.'),
      ),
    );
    renderCards();
    fireEvent.click(button('Revelar o amigo secreto de Lucas'));
    await settleResponses();
    expect(card('Lucas').getByRole('alert')).toHaveTextContent('Falha no servidor.');
    expect(card('Lucas').queryByTestId('gift')).not.toBeInTheDocument();
    expect(card('Bia').queryByRole('alert')).not.toBeInTheDocument();

    mockResults();
    fireEvent.click(button('Revelar o amigo secreto de Lucas'));
    await settleResponses();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(card('Lucas').getByTestId('gift')).toHaveClass('gift-shake');
    await advanceReveal(900);
    expect(card('Lucas').getByText('Carla')).toBeInTheDocument();
  });

  it('se a resposta vier sem o dependente, mostra um erro em vez de balançar para sempre', async () => {
    mockResults([]);
    renderCards([LUCAS]);
    fireEvent.click(button('Revelar o amigo secreto de Lucas'));
    await settleResponses();
    expect(screen.getByRole('alert')).toHaveTextContent('Algo deu errado. Tente novamente.');
    expect(screen.queryByTestId('gift')).not.toBeInTheDocument();

    mockResults();
    fireEvent.click(button('Revelar o amigo secreto de Lucas'));
    await settleResponses();
    await advanceReveal(900);
    expect(screen.getByText('Carla')).toBeInTheDocument();
  });

  it('sem internet, mostra o erro em vez de esperar a conexão voltar', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-dependents/secret-friends', () => HttpResponse.error()),
    );
    onlineManager.setOnline(false);
    try {
      renderCards([LUCAS]);
      fireEvent.click(button('Revelar o amigo secreto de Lucas'));
      await settleResponses();
      expect(screen.getByRole('alert')).toBeInTheDocument();
    } finally {
      onlineManager.setOnline(true);
    }
  });
});
