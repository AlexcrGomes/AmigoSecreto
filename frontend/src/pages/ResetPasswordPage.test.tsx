import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { Route, Routes, useLocation } from 'react-router';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { server } from '../test/server';
import { mockSession, renderWithProviders } from '../test/render';
import { ResetPasswordPage } from './ResetPasswordPage';

const TOKEN = 'tok-secreto-123';
const INVALID =
  'Este link não vale mais. Pode ter vencido, já sido usado ou ter sido substituído por um pedido mais novo.';
const CHECK = '/api/v1/auth/password-reset/check';
const CONFIRM = '/api/v1/auth/password-reset/confirm';

function problem(
  status: number,
  detail: string,
  extra: object = {},
  headers: Record<string, string> = {},
) {
  return HttpResponse.json(
    { status, detail, ...extra },
    { status, headers: { 'Content-Type': 'application/problem+json', ...headers } },
  );
}

function LoginProbe() {
  const location = useLocation();
  const state = location.state as { senhaRedefinida?: boolean } | null;
  return <h1>Entrar {state?.senhaRedefinida ? '(senha redefinida)' : ''}</h1>;
}

function renderReset(hash: string | null = `#token=${TOKEN}`) {
  mockSession(null);
  window.history.replaceState(null, '', '/redefinir-senha' + (hash ?? ''));
  return renderWithProviders(
    <Routes>
      <Route path="/redefinir-senha" element={<ResetPasswordPage />} />
      <Route path="/esqueci-senha" element={<h1>Esqueci minha senha</h1>} />
      <Route path="/entrar" element={<LoginProbe />} />
    </Routes>,
    { route: '/redefinir-senha' },
  );
}

async function fillAndSubmit(password: string, confirm = password) {
  await userEvent.type(await screen.findByLabelText('Nova senha'), password);
  await userEvent.type(screen.getByLabelText('Confirmar nova senha'), confirm);
  await userEvent.click(screen.getByRole('button', { name: 'Salvar nova senha' }));
}

beforeEach(() => {
  window.localStorage.clear();
  window.sessionStorage.clear();
});

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

describe('ResetPasswordPage — conferência do link', () => {
  it('lê o token do fragmento, apaga-o do endereço e confere no corpo, com carregamento', async () => {
    let body: unknown;
    let requestUrl = '';
    server.use(
      http.post(CHECK, async ({ request }) => {
        body = await request.json();
        requestUrl = request.url;
        await delay(50);
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderReset();

    expect(window.location.hash).toBe('');
    expect(window.location.href).not.toContain(TOKEN);
    expect(screen.getByRole('status', { name: /Conferindo/ })).toBeInTheDocument();
    expect(await screen.findByLabelText('Nova senha')).toBeInTheDocument();
    expect(body).toEqual({ token: TOKEN });
    expect(requestUrl).not.toContain(TOKEN);
  });

  it('sem token no fragmento mostra "link inválido" e não chama a API', async () => {
    let calls = 0;
    server.use(
      http.post(CHECK, () => {
        calls++;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderReset(null);

    expect(await screen.findByText(INVALID)).toBeInTheDocument();
    expect(calls).toBe(0);
    expect(screen.getByRole('link', { name: 'Pedir um novo link' })).toHaveAttribute(
      'href',
      '/esqueci-senha',
    );
    expect(screen.getByRole('link', { name: 'Voltar para entrar' })).toHaveAttribute(
      'href',
      '/entrar',
    );
  });

  it('422 ao conferir mostra "link inválido"', async () => {
    server.use(http.post(CHECK, () => problem(422, 'x', { type: '/problems/reset-link-invalid' })));
    renderReset();

    expect(await screen.findByText(INVALID)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Pedir um novo link' })).toBeInTheDocument();
  });

  it('429 mostra a mensagem do limite com a espera', async () => {
    server.use(http.post(CHECK, () => problem(429, 'x', {}, { 'Retry-After': '600' })));
    renderReset();

    expect(
      await screen.findByText('Muitas tentativas. Tente novamente em 10 minutos.'),
    ).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Pedir um novo link' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Voltar para entrar' })).toBeInTheDocument();
  });

  it('429 sem Retry-After usa a mensagem genérica do limite', async () => {
    server.use(http.post(CHECK, () => problem(429, 'x')));
    renderReset();

    expect(
      await screen.findByText('Muitas tentativas. Tente novamente em alguns minutos.'),
    ).toBeInTheDocument();
  });

  it('falha de rede ao conferir mostra o erro com opção de pedir novo link', async () => {
    server.use(http.post(CHECK, () => HttpResponse.error()));
    renderReset();

    expect(await screen.findByRole('alert')).toHaveTextContent('Sem conexão.');
    expect(screen.getByRole('link', { name: 'Pedir um novo link' })).toBeInTheDocument();
  });

  it('"Pedir um novo link" leva a /esqueci-senha', async () => {
    renderReset(null);

    await userEvent.click(await screen.findByRole('link', { name: 'Pedir um novo link' }));

    expect(await screen.findByRole('heading', { name: 'Esqueci minha senha' })).toBeInTheDocument();
  });
});

describe('ResetPasswordPage — nova senha', () => {
  beforeEach(() => {
    server.use(http.post(CHECK, () => new HttpResponse(null, { status: 204 })));
  });

  it('campos com autocomplete new-password e a dica da regra', async () => {
    renderReset();

    const password = await screen.findByLabelText('Nova senha');
    expect(password).toHaveAttribute('autocomplete', 'new-password');
    expect(password).toHaveAttribute('type', 'password');
    expect(password).toHaveAccessibleDescription('De 8 a 64 caracteres');
    expect(screen.getByLabelText('Confirmar nova senha')).toHaveAttribute(
      'autocomplete',
      'new-password',
    );
    expect(screen.queryByRole('button', { name: /mostrar|ocultar/i })).not.toBeInTheDocument();
  });

  it('senha curta ou confirmação diferente mostram o erro e não enviam nada', async () => {
    let calls = 0;
    server.use(
      http.post(CONFIRM, () => {
        calls++;
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderReset();

    await fillAndSubmit('curta', 'outra');

    expect(
      await screen.findByText('A senha deve ter entre 8 e 64 caracteres.'),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('Nova senha')).toHaveAttribute('aria-invalid', 'true');
    expect(calls).toBe(0);
  });

  it('confirmação diferente com senha válida mostra "As senhas não conferem." no campo', async () => {
    renderReset();

    await fillAndSubmit('senha-forte', 'senha-outra');

    expect(await screen.findByText('As senhas não conferem.')).toBeInTheDocument();
    expect(screen.getByLabelText('Confirmar nova senha')).toHaveAttribute('aria-invalid', 'true');
  });

  it('204 envia token e senha no corpo e vai para /entrar com o aviso de sucesso', async () => {
    let body: unknown;
    let requestUrl = '';
    server.use(
      http.post(CONFIRM, async ({ request }) => {
        body = await request.json();
        requestUrl = request.url;
        await delay(50);
        return new HttpResponse(null, { status: 204 });
      }),
    );
    renderReset();

    await fillAndSubmit('senha-nova-1');

    expect(screen.getByRole('button', { name: /Salvar nova senha/ })).toHaveAttribute(
      'aria-busy',
      'true',
    );
    expect(
      await screen.findByRole('heading', { name: /Entrar \(senha redefinida\)/ }),
    ).toBeInTheDocument();
    expect(body).toEqual({ token: TOKEN, password: 'senha-nova-1' });
    expect(requestUrl).not.toContain(TOKEN);
  });

  it('422 ao enviar troca para o estado de link inválido', async () => {
    server.use(
      http.post(CONFIRM, () => problem(422, 'x', { type: '/problems/reset-link-invalid' })),
    );
    renderReset();

    await fillAndSubmit('senha-nova-1');

    expect(await screen.findByText(INVALID)).toBeInTheDocument();
    expect(screen.queryByLabelText('Nova senha')).not.toBeInTheDocument();
  });

  it('400 mostra a mensagem no campo e mantém o formulário', async () => {
    server.use(
      http.post(CONFIRM, () =>
        problem(400, 'Dados inválidos.', {
          errors: [{ field: 'password', message: 'A senha deve ter entre 8 e 64 caracteres.' }],
        }),
      ),
    );
    renderReset();

    await fillAndSubmit('senha-nova-1');

    expect(
      await screen.findByText('A senha deve ter entre 8 e 64 caracteres.'),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('Nova senha')).toHaveAttribute('aria-invalid', 'true');
  });

  it.each([
    ['rede', () => HttpResponse.error()],
    ['5xx', () => new HttpResponse(null, { status: 503 })],
  ])('falha de %s mostra erro no topo sem perder o digitado', async (_nome, resolver) => {
    server.use(http.post(CONFIRM, resolver));
    renderReset();

    await fillAndSubmit('senha-nova-1');

    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(screen.getByLabelText('Nova senha')).toHaveValue('senha-nova-1');
    expect(screen.getByLabelText('Confirmar nova senha')).toHaveValue('senha-nova-1');
  });

  it('o token nunca é renderizado nem gravado em localStorage/sessionStorage', async () => {
    renderReset();
    await screen.findByLabelText('Nova senha');

    expect(document.body.innerHTML).not.toContain(TOKEN);
    expect(JSON.stringify({ ...window.localStorage })).not.toContain(TOKEN);
    expect(JSON.stringify({ ...window.sessionStorage })).not.toContain(TOKEN);
  });
});
