import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { http, HttpResponse } from 'msw';
import { describe, expect, it } from 'vitest';
import type { NotificationSettings } from '../api/notifications';
import { ANA, mockSession, renderWithProviders } from '../test/render';
import { server } from '../test/server';
import { NotificationsPage } from './NotificationsPage';

const URL = '/api/v1/notifications/settings';
const LABEL = 'Receber avisos de status por e-mail';

function renderPage(settings: Partial<NotificationSettings> = {}) {
  mockSession(ANA);
  server.use(
    http.get(URL, () =>
      HttpResponse.json({
        statusEmailEnabled: true,
        emailAvailable: true,
        pushPublicKey: null,
        ...settings,
      }),
    ),
  );
  renderWithProviders(<NotificationsPage />, { route: '/avisos' });
}

const serverError = () =>
  HttpResponse.json(
    { detail: 'Algo falhou no servidor.' },
    { status: 500, headers: { 'Content-Type': 'application/problem+json' } },
  );

describe('NotificationsPage', () => {
  it('mostra a escolha atual com a explicação', async () => {
    renderPage({ statusEmailEnabled: false });

    const toggle = await screen.findByRole('switch', { name: LABEL });
    expect(toggle).not.toBeChecked();
    expect(toggle).toHaveAccessibleDescription(/e-mails de segurança da conta continuam/);
    expect(screen.getByRole('heading', { level: 1, name: 'Avisos' })).toBeInTheDocument();
  });

  it('desligar salva no servidor', async () => {
    const bodies: unknown[] = [];
    renderPage();
    server.use(
      http.put(URL, async ({ request }) => {
        bodies.push(await request.json());
        return HttpResponse.json({
          statusEmailEnabled: false,
          emailAvailable: true,
          pushPublicKey: null,
        });
      }),
    );

    await userEvent.click(await screen.findByRole('switch', { name: LABEL }));

    await waitFor(() => expect(screen.getByRole('switch', { name: LABEL })).toBeEnabled());
    expect(screen.getByRole('switch', { name: LABEL })).not.toBeChecked();
    expect(bodies).toEqual([{ statusEmailEnabled: false }]);
  });

  it('se não salvar, a chave volta e o erro aparece', async () => {
    renderPage();
    server.use(http.put(URL, serverError));

    await userEvent.click(await screen.findByRole('switch', { name: LABEL }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Algo falhou no servidor.');
    expect(screen.getByRole('switch', { name: LABEL })).toBeChecked();
  });

  it('sem e-mail no servidor, não mostra a chave', async () => {
    renderPage({ emailAvailable: false });

    expect(await screen.findByText(/não estão disponíveis/)).toBeInTheDocument();
    expect(screen.queryByRole('switch')).not.toBeInTheDocument();
  });

  it('erro ao carregar permite tentar de novo', async () => {
    renderPage();
    server.use(http.get(URL, serverError, { once: true }));

    await userEvent.click(await screen.findByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByRole('switch', { name: LABEL })).toBeChecked();
  });
});
