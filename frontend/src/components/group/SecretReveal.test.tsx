import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import type { RevealPhase } from '../../hooks/useReveal';
import { SecretReveal } from './SecretReveal';

function reveal(phase: RevealPhase, { name = 'Carla', reducedMotion = false } = {}) {
  return <SecretReveal phase={phase} name={name} reducedMotion={reducedMotion} />;
}

describe('SecretReveal', () => {
  it('oculto, mostra só os pontos, mesmo recebendo o nome', () => {
    const { container } = render(reveal('hidden'));

    expect(screen.getByLabelText('Nome oculto')).toHaveTextContent('••••••');
    expect(container.innerHTML).not.toContain('Carla');
    expect(screen.queryByTestId('gift')).not.toBeInTheDocument();
  });

  it('no suspense, o presente balança e o nome não está na página', () => {
    const { container } = render(reveal('suspense'));

    expect(screen.getByTestId('gift')).toHaveClass('gift-shake');
    expect(screen.getByRole('status', { name: 'Revelando' })).toBeInTheDocument();
    expect(screen.queryByTestId('confetti')).not.toBeInTheDocument();
    expect(container.innerHTML).not.toContain('Carla');
  });

  it('na abertura, o presente abre com confetes e o nome aparece uma única vez', () => {
    const { container } = render(reveal('opening'));

    expect(screen.getByTestId('gift')).toHaveClass('gift-open');
    expect(screen.getByTestId('confetti').children).toHaveLength(16);
    expect(screen.getByText('Carla')).toHaveClass('reveal-name', 'wrap-anywhere');
    expect(container.innerHTML.split('Carla')).toHaveLength(2);
  });

  it('no fim, fica só o nome, sem nada que possa animar de novo', () => {
    render(reveal('shown'));

    expect(screen.getByText('Carla')).not.toHaveClass('reveal-name');
    expect(screen.queryByTestId('gift')).not.toBeInTheDocument();
    expect(screen.queryByTestId('confetti')).not.toBeInTheDocument();
  });

  it('os enfeites são ignorados por toques e leitores de tela', () => {
    render(reveal('opening'));

    const decoration = screen.getByTestId('gift').closest('[aria-hidden="true"]');
    expect(decoration).toHaveClass('pointer-events-none', 'overflow-hidden');
    expect(decoration).toContainElement(screen.getByTestId('confetti'));
    expect(decoration).not.toContainElement(screen.getByText('Carla'));
  });

  it.each(['suspense', 'opening'] as const)('em %s, é igual para qualquer nome', (phase) => {
    const first = render(reveal(phase, { name: 'Ana' }));
    const html = first.container.innerHTML.replace('Ana', '');
    first.unmount();
    const second = render(reveal(phase, { name: 'Maximiliano' }));

    expect(second.container.innerHTML.replace('Maximiliano', '')).toBe(html);
  });
});
