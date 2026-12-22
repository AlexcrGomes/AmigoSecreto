import { act, renderHook } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { OPENING_MS, SUSPENSE_MS, useReveal, type RevealInput } from './useReveal';

const HIDDEN: RevealInput = { active: false, ready: false, reducedMotion: false };

function render(initial: Partial<RevealInput> = {}) {
  let input = { ...HIDDEN, ...initial };
  const hook = renderHook((props: RevealInput) => useReveal(props), { initialProps: input });
  return {
    phase: () => hook.result.current,
    set(change: Partial<RevealInput>) {
      input = { ...input, ...change };
      hook.rerender(input);
    },
    unmount: hook.unmount,
  };
}

function advance(ms: number) {
  act(() => vi.advanceTimersByTime(ms));
}

describe('useReveal', () => {
  beforeEach(() => vi.useFakeTimers());
  afterEach(() => vi.useRealTimers());

  it('os prazos cabem na especificação: nome em até 2 s e fim em até 4 s (SC-001)', () => {
    expect(SUSPENSE_MS).toBe(900);
    expect(OPENING_MS).toBe(1800);
  });

  it('percorre suspense, abertura e revelado, mesmo com o resultado já disponível', () => {
    const reveal = render({ ready: true });
    expect(reveal.phase()).toBe('hidden');

    reveal.set({ active: true });
    expect(reveal.phase()).toBe('suspense');
    advance(SUSPENSE_MS - 1);
    expect(reveal.phase()).toBe('suspense');
    advance(1);
    expect(reveal.phase()).toBe('opening');
    advance(OPENING_MS - 1);
    expect(reveal.phase()).toBe('opening');
    advance(1);
    expect(reveal.phase()).toBe('shown');
    expect(vi.getTimerCount()).toBe(0);
  });

  it('com o resultado atrasado, espera e abre assim que ele chega', () => {
    const reveal = render({ active: true });
    advance(5000);
    expect(reveal.phase()).toBe('suspense');

    reveal.set({ ready: true });
    expect(reveal.phase()).toBe('opening');
  });

  it.each([
    ['no suspense', 100],
    ['na abertura', SUSPENSE_MS + 100],
    ['depois de revelado', SUSPENSE_MS + OPENING_MS],
  ])('ocultar %s volta ao início e limpa os temporizadores', (_when, elapsed) => {
    const reveal = render({ active: true, ready: true });
    advance(SUSPENSE_MS);
    advance(elapsed);

    reveal.set({ active: false });
    expect(reveal.phase()).toBe('hidden');
    expect(vi.getTimerCount()).toBe(0);

    reveal.set({ active: true });
    expect(reveal.phase()).toBe('suspense');
    advance(SUSPENSE_MS);
    expect(reveal.phase()).toBe('opening');
  });

  it('desmontar limpa os temporizadores', () => {
    const reveal = render({ active: true });
    expect(vi.getTimerCount()).toBe(1);
    reveal.unmount();
    expect(vi.getTimerCount()).toBe(0);
  });

  it('novas renderizações depois de revelado não reiniciam nada', () => {
    const reveal = render({ active: true, ready: true });
    advance(SUSPENSE_MS);
    advance(OPENING_MS);

    reveal.set({ ready: true });
    expect(reveal.phase()).toBe('shown');
    expect(vi.getTimerCount()).toBe(0);
  });

  it('com "reduzir movimento", mostra assim que o resultado chega', () => {
    const reveal = render({ active: true, reducedMotion: true });
    expect(reveal.phase()).toBe('suspense');

    reveal.set({ ready: true });
    expect(reveal.phase()).toBe('shown');

    // Desligar a preferência depois não faz o nome sumir nem anima de novo
    reveal.set({ reducedMotion: false });
    advance(SUSPENSE_MS + OPENING_MS);
    expect(reveal.phase()).toBe('shown');
  });

  it.each([100, SUSPENSE_MS])(
    'ligar "reduzir movimento" no meio (%i ms) vale na hora',
    (elapsed) => {
      const reveal = render({ active: true, ready: true });
      advance(elapsed);

      reveal.set({ reducedMotion: true });
      expect(reveal.phase()).toBe('shown');
      expect(vi.getTimerCount()).toBe(0);
    },
  );
});
