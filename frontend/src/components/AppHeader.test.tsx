import { screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ANA, mockSession, renderWithProviders } from '../test/render';
import { AppHeader } from './AppHeader';

/** Cabeçalho compacto do celular: a marca e o sino dos avisos. A navegação e o "Sair" ficam na AppNavigation. */
describe('AppHeader', () => {
  it('sem sessão mostra só o nome do app', async () => {
    mockSession(null);
    renderWithProviders(<AppHeader />);

    expect(screen.getByRole('banner')).toHaveTextContent('Amigo Secreto');
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(screen.queryByRole('button', { name: 'Sair' })).not.toBeInTheDocument();
    expect(screen.queryByRole('navigation')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Avisos' })).not.toBeInTheDocument();
  });

  it('com sessão mostra a marca, que leva para Meus grupos, e o sino dos avisos', async () => {
    mockSession(ANA);
    renderWithProviders(<AppHeader />, { route: '/grupos/1' });

    const home = screen.getByRole('link', { name: 'Amigo Secreto' });
    expect(home).toHaveAttribute('href', '/');
    const bell = await screen.findByRole('link', { name: 'Avisos' });
    expect(bell).toHaveAttribute('href', '/avisos');
    expect(bell).not.toHaveAttribute('aria-current');
    expect(screen.queryByRole('button', { name: 'Sair' })).not.toBeInTheDocument();
  });

  it('em /avisos o sino fica marcado', async () => {
    mockSession(ANA);
    renderWithProviders(<AppHeader />, { route: '/avisos' });

    expect(await screen.findByRole('link', { name: 'Avisos' })).toHaveAttribute(
      'aria-current',
      'page',
    );
  });
});
