import { onlineManager, QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { fireEvent, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../ui/Toast';
import { problem } from '../../test/groups';
import { setMediaMatcher } from '../../test/media';
import { advanceReveal, settleResponses, useFakeRevealClock } from '../../test/reveal';
import { server } from '../../test/server';
import { SecretFriendCard, secretFriendKey } from './SecretFriendCard';

function renderCard() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  render(
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <SecretFriendCard groupId="g-1" />
      </ToastProvider>
    </QueryClientProvider>,
  );
  return queryClient;
}

const reducedMotion = (query: string) => query.includes('prefers-reduced-motion');

// Sem a animação, para não esperar o suspense: ela tem o próprio bloco abaixo (feature 008, R99)
describe('SecretFriendCard', () => {
  beforeEach(() => setMediaMatcher(reducedMotion));
  afterEach(() => vi.restoreAllMocks());

  it('começa com o nome oculto e sem buscar nada', () => {
    let calls = 0;
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () => {
        calls += 1;
        return HttpResponse.json({ name: 'Carla' });
      }),
    );
    renderCard();

    expect(screen.getByText('••••••')).toBeInTheDocument();
    expect(screen.queryByText('Carla')).not.toBeInTheDocument();
    expect(calls).toBe(0);
  });

  it('"Revelar" busca e mostra o nome; "Ocultar" esconde e descarta da memória', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () => HttpResponse.json({ name: 'Carla' })),
    );
    const queryClient = renderCard();

    await userEvent.click(screen.getByRole('button', { name: 'Revelar' }));
    expect(await screen.findByText('Carla')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Ocultar' }));
    expect(screen.queryByText('Carla')).not.toBeInTheDocument();
    expect(screen.getByText('••••••')).toBeInTheDocument();
    expect(queryClient.getQueryData(secretFriendKey('g-1'))).toBeUndefined();
  });

  it('nada é gravado em localStorage nem sessionStorage', async () => {
    const setItem = vi.spyOn(Storage.prototype, 'setItem');
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () => HttpResponse.json({ name: 'Carla' })),
    );
    renderCard();

    await userEvent.click(screen.getByRole('button', { name: 'Revelar' }));
    await screen.findByText('Carla');

    expect(setItem).not.toHaveBeenCalled();
    expect(JSON.stringify({ ...localStorage, ...sessionStorage })).not.toContain('Carla');
  });

  it('a consulta não fica em cache (gcTime 0)', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () => HttpResponse.json({ name: 'Carla' })),
    );
    const queryClient = renderCard();

    await userEvent.click(screen.getByRole('button', { name: 'Revelar' }));
    await screen.findByText('Carla');

    const query = queryClient.getQueryCache().find({ queryKey: secretFriendKey('g-1') });
    expect(query?.options).toMatchObject({ gcTime: 0, staleTime: 0 });
  });

  it('erro ao revelar mostra a mensagem e mantém o nome oculto', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () =>
        problem(409, 'O sorteio deste grupo ainda não foi realizado.', '/problems/group-not-drawn'),
      ),
    );
    renderCard();

    await userEvent.click(screen.getByRole('button', { name: 'Revelar' }));

    expect(await screen.findByRole('alert')).toHaveTextContent(
      'O sorteio deste grupo ainda não foi realizado.',
    );
    expect(screen.getByText('••••••')).toBeInTheDocument();
  });

  // ---- teclado e leitor de tela (US2 da 008) ----

  it.each(['{Enter}', ' '])('revela e oculta com a tecla "%s" sem perder o foco', async (key) => {
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () => HttpResponse.json({ name: 'Carla' })),
    );
    renderCard();
    const button = screen.getByRole('button', { name: 'Revelar' });
    button.focus();

    await userEvent.keyboard(key);
    expect(button).toHaveFocus();
    expect(await screen.findByRole('button', { name: 'Ocultar' })).toBe(button);
    expect(button).toHaveFocus();
    expect(screen.getByText('Carla').closest('[aria-live="polite"]')).toHaveTextContent(
      /^Seu amigo secreto é Carla$/,
    );

    await userEvent.keyboard(key);
    expect(screen.getByRole('button', { name: 'Revelar' })).toBe(button);
    expect(button).toHaveFocus();
  });

  // ---- lista de desejos de quem o usuário tirou (US2 da 003) ----

  it('"Revelar" mostra também a lista de desejos; "Ocultar" esconde os dois', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () =>
        HttpResponse.json({
          name: 'Carla',
          wishlist: [{ description: 'Perfume', url: null }],
          wishlistUpdatedAt: '2026-12-21T15:00:00Z',
        }),
      ),
    );
    renderCard();

    await userEvent.click(screen.getByRole('button', { name: 'Revelar' }));
    expect(await screen.findByText('Perfume')).toBeInTheDocument();
    expect(screen.getByText('Atualizada em 21/12')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Ocultar' }));
    expect(screen.queryByText('Carla')).not.toBeInTheDocument();
    expect(screen.queryByText('Perfume')).not.toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Lista de desejos' })).not.toBeInTheDocument();
  });

  it('antes de revelar, a lista não aparece', () => {
    renderCard();

    expect(screen.queryByRole('heading', { name: 'Lista de desejos' })).not.toBeInTheDocument();
  });

  // ---- visual novo (feature 005, FR-014 e research R50) ----

  it('é um cartão de destaque e, oculto, o nome não está na página', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () => HttpResponse.json({ name: 'Carla' })),
    );
    renderCard();

    const heading = screen.getByRole('heading', { name: 'Seu amigo secreto' });
    expect(heading.closest('.lg-glass')).not.toBeNull();
    expect(document.body.textContent).not.toContain('Carla');

    await userEvent.click(screen.getByRole('button', { name: 'Revelar' }));
    expect(await screen.findByText('Carla')).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Ocultar' }));
    expect(document.body.textContent).not.toContain('Carla');
  });

  it('com "reduzir movimento", o nome aparece sem animação', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () => HttpResponse.json({ name: 'Carla' })),
    );
    renderCard();

    await userEvent.click(screen.getByRole('button', { name: 'Revelar' }));

    expect(await screen.findByText('Carla')).not.toHaveClass('reveal-name');
    expect(screen.queryByTestId('gift')).not.toBeInTheDocument();
  });

  it('mostra o valor do presente junto da lista revelada', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () =>
        HttpResponse.json({ name: 'Carla', wishlist: [], wishlistUpdatedAt: null }),
      ),
    );
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <ToastProvider>
          <SecretFriendCard groupId="g-1" giftValue={80} />
        </ToastProvider>
      </QueryClientProvider>,
    );

    expect(screen.queryByText(/Valor do presente/)).not.toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Revelar' }));

    expect(await screen.findByText('R$ 80')).toBeInTheDocument();
  });
});

describe('SecretFriendCard — animação (feature 008)', () => {
  beforeEach(useFakeRevealClock);
  afterEach(() => {
    vi.useRealTimers();
    vi.restoreAllMocks();
  });

  function mockFriend() {
    let calls = 0;
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () => {
        calls += 1;
        return HttpResponse.json({
          name: 'Carla',
          wishlist: [{ description: 'Perfume', url: null }],
          wishlistUpdatedAt: null,
        });
      }),
    );
    return () => calls;
  }

  const button = (name: string) => screen.getByRole('button', { name });

  it('o nome só entra na página quando o presente abre, e termina parado', async () => {
    const queryClient = renderCardAfter(mockFriend);

    fireEvent.click(button('Revelar'));
    await settleResponses();
    await advanceReveal(899);
    // A resposta já chegou, mas nada dela está na página
    expect(queryClient.getQueryData(secretFriendKey('g-1'))).toMatchObject({ name: 'Carla' });
    expect(screen.getByTestId('gift')).toHaveClass('gift-shake');
    expect(document.body.innerHTML).not.toMatch(/Carla|Perfume/);

    await advanceReveal(1);
    expect(screen.getByText('Carla')).toHaveClass('reveal-name');
    expect(screen.getByText('Perfume')).toBeInTheDocument();
    expect(screen.getByTestId('confetti')).toBeInTheDocument();

    await advanceReveal(1800);
    expect(screen.getByText('Carla')).not.toHaveClass('reveal-name');
    expect(screen.queryByTestId('gift')).not.toBeInTheDocument();
  });

  it('"Ocultar" no meio da abertura some com tudo; revelar de novo repete a animação', async () => {
    const queryClient = renderCardAfter(mockFriend);
    fireEvent.click(button('Revelar'));
    await settleResponses();
    await advanceReveal(1000);

    fireEvent.click(button('Ocultar'));
    expect(document.body.innerHTML).not.toMatch(/Carla|Perfume/);
    expect(screen.queryByTestId('gift')).not.toBeInTheDocument();
    expect(queryClient.getQueryData(secretFriendKey('g-1'))).toBeUndefined();

    fireEvent.click(button('Revelar'));
    await settleResponses();
    expect(screen.getByTestId('gift')).toHaveClass('gift-shake');
    expect(screen.queryByText('Carla')).not.toBeInTheDocument();
    await advanceReveal(900);
    expect(screen.getByText('Carla')).toHaveClass('reveal-name');
  });

  it('toques repetidos contam como um só', async () => {
    const calls = mockFriend();
    renderCard();

    fireEvent.click(button('Revelar'), { detail: 1 });
    fireEvent.click(button('Revelar'), { detail: 2 });
    await settleResponses();
    await advanceReveal(900);
    fireEvent.click(button('Ocultar'), { detail: 2 });

    expect(screen.getByText('Carla')).toBeInTheDocument();
    expect(calls()).toBe(1);
  });

  it('a volta da conexão não busca de novo nem repete a animação', async () => {
    const calls = mockFriend();
    renderCard();
    fireEvent.click(button('Revelar'));
    await settleResponses();
    await advanceReveal(900);
    await advanceReveal(1800);

    onlineManager.setOnline(false);
    onlineManager.setOnline(true);
    await settleResponses();

    expect(calls()).toBe(1);
    expect(screen.getByText('Carla')).not.toHaveClass('reveal-name');
    expect(screen.queryByTestId('gift')).not.toBeInTheDocument();
  });

  it('nada vai para o armazenamento nem para o console', async () => {
    const setItem = vi.spyOn(Storage.prototype, 'setItem');
    const logs = (['log', 'info', 'warn', 'error', 'debug'] as const).map((level) =>
      vi.spyOn(console, level),
    );
    renderCardAfter(mockFriend);
    fireEvent.click(button('Revelar'));
    await settleResponses();
    await advanceReveal(900);
    await advanceReveal(1800);

    expect(screen.getByText('Carla')).toBeInTheDocument();
    expect(setItem).not.toHaveBeenCalled();
    logs.forEach((log) => expect(log).not.toHaveBeenCalled());
  });

  // ---- demora e erro (US3) ----

  it('numa demora, o presente continua balançando e abre assim que o resultado chega', async () => {
    let respond = () => {};
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', async () => {
        await new Promise<void>((resolve) => (respond = resolve));
        return HttpResponse.json({ name: 'Carla' });
      }),
    );
    renderCard();
    fireEvent.click(button('Revelar'));
    await settleResponses();
    await advanceReveal(5000);
    expect(screen.getByTestId('gift')).toHaveClass('gift-shake');
    expect(button('Revelar')).toHaveAttribute('aria-busy', 'true');

    respond();
    await settleResponses();
    expect(screen.getByText('Carla')).toHaveClass('reveal-name');
  });

  it('um erro para a animação sem perder o foco, e a nova tentativa recomeça o suspense', async () => {
    server.use(
      http.get('/api/v1/groups/g-1/my-secret-friend', () => problem(500, 'Falha no servidor.')),
    );
    renderCard();
    button('Revelar').focus();
    fireEvent.click(button('Revelar'));
    await settleResponses();

    expect(screen.getByRole('alert')).toHaveTextContent('Falha no servidor.');
    expect(screen.queryByTestId('gift')).not.toBeInTheDocument();
    expect(screen.getByText('••••••')).toBeInTheDocument();
    expect(button('Revelar')).toHaveFocus();
    expect(button('Revelar')).not.toHaveAttribute('aria-busy');

    mockFriend();
    fireEvent.click(button('Revelar'));
    await settleResponses();
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    expect(screen.getByTestId('gift')).toHaveClass('gift-shake');
    await advanceReveal(900);
    expect(screen.getByText('Carla')).toBeInTheDocument();
  });

  it('sem internet, mostra o erro em vez de esperar a conexão voltar', async () => {
    server.use(http.get('/api/v1/groups/g-1/my-secret-friend', () => HttpResponse.error()));
    onlineManager.setOnline(false);
    try {
      renderCard();
      fireEvent.click(button('Revelar'));
      await settleResponses();

      expect(screen.getByRole('alert')).toBeInTheDocument();
      expect(screen.queryByTestId('gift')).not.toBeInTheDocument();
    } finally {
      onlineManager.setOnline(true);
    }
  });

  function renderCardAfter(mock: () => unknown) {
    mock();
    return renderCard();
  }
});
