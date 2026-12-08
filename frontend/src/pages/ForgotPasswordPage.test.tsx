import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { delay, http, HttpResponse } from 'msw';
import { Route, Routes } from 'react-router';
import { describe, expect, it } from 'vitest';
import { server } from '../test/server';
import { mockSession, renderWithProviders } from '../test/render';
import { ForgotPasswordPage } from './ForgotPasswordPage';

const NOTICE =
  'Se houver uma conta com esse e-mail, enviamos as instruções. O link vale por 30 minutos. Confira também a caixa de spam.';
const SEND_ERROR = 'Não foi possível enviar agora. Tente de novo.';

function renderForgot() {
  mockSession(null);
  return renderWithProviders(
    <Routes>
      <Route path="/esqueci-senha" element={<ForgotPasswordPage />} />
      <Route path="/entrar" element={<h1>Tela de entrada</h1>} />
    </Routes>,
    { route: '/esqueci-senha' },
  );
}

async function send(email: string) {
  await userEvent.type(await screen.findByLabelText('E-mail'), email);
  await userEvent.click(screen.getByRole('button', { name: 'Enviar link' }));
}

describe('ForgotPasswordPage', () => {
  it('mostra título, explicação e campo de e-mail com autocomplete', async () => {
    renderForgot();

    expect(
      await screen.findByRole('heading', { level: 1, name: 'Esqueci minha senha' }),
    ).toBeVisible();
    expect(
      screen.getByText(
        'Informe o e-mail da sua conta e enviaremos um link para criar uma nova senha.',
      ),
    ).toBeInTheDocument();
    expect(screen.getByLabelText('E-mail')).toHaveAttribute('autocomplete', 'email');
    expect(screen.getByRole('link', { name: 'Voltar para entrar' })).toHaveAttribute(
      'href',
      '/entrar',
    );
  });

  it('e-mail inválido mostra o erro no campo e não chama a API', async () => {
    renderForgot();
    let calls = 0;
    server.use(
      http.post('/api/v1/auth/password-reset/request', () => {
        calls++;
        return new HttpResponse(null, { status: 202 });
      }),
    );

    await send('ana');

    expect(await screen.findByText('Informe um e-mail válido.')).toBeInTheDocument();
    expect(screen.getByLabelText('E-mail')).toHaveAttribute('aria-invalid', 'true');
    expect(calls).toBe(0);
  });

  it('e-mail válido envia { email }, mostra carregamento e troca o formulário pelo aviso', async () => {
    renderForgot();
    let body: unknown;
    server.use(
      http.post('/api/v1/auth/password-reset/request', async ({ request }) => {
        body = await request.json();
        await delay(50);
        return new HttpResponse(null, { status: 202 });
      }),
    );

    await send(' ana@x.com ');

    expect(screen.getByRole('button', { name: /Enviar link/ })).toHaveAttribute(
      'aria-busy',
      'true',
    );
    expect(await screen.findByText(NOTICE)).toBeInTheDocument();
    expect(body).toEqual({ email: 'ana@x.com' });
    expect(screen.queryByLabelText('E-mail')).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Voltar para entrar' })).toBeInTheDocument();
  });

  it('o aviso é o mesmo para qualquer e-mail', async () => {
    renderForgot();
    server.use(
      http.post(
        '/api/v1/auth/password-reset/request',
        () => new HttpResponse(null, { status: 202 }),
      ),
    );

    await send('naoexiste@x.com');

    expect((await screen.findByText(NOTICE)).textContent).toBe(NOTICE);
  });

  it.each([
    ['rede', () => HttpResponse.error()],
    ['5xx', () => new HttpResponse(null, { status: 503 })],
  ])('falha de %s mostra o erro e mantém o formulário', async (_nome, resolver) => {
    renderForgot();
    server.use(http.post('/api/v1/auth/password-reset/request', resolver));

    await send('ana@x.com');

    expect(await screen.findByRole('alert')).toHaveTextContent(SEND_ERROR);
    expect(screen.getByLabelText('E-mail')).toHaveValue('ana@x.com');
    expect(screen.getByRole('button', { name: 'Enviar link' })).toBeEnabled();
  });

  it('"Voltar para entrar" leva a /entrar', async () => {
    renderForgot();

    await userEvent.click(await screen.findByRole('link', { name: 'Voltar para entrar' }));

    expect(await screen.findByRole('heading', { name: 'Tela de entrada' })).toBeInTheDocument();
  });
});
