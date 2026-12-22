import { act } from '@testing-library/react';
import { vi } from 'vitest';

/**
 * Relógio falso para os prazos da revelação (feature 008). Só os temporizadores: `setImmediate` segue
 * real para as respostas do MSW chegarem.
 */
export function useFakeRevealClock() {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'setInterval', 'clearInterval'] });
}

export async function advanceReveal(ms: number) {
  await act(() => vi.advanceTimersByTimeAsync(ms));
}

/** Deixa as respostas pendentes chegarem à tela sem passar o tempo da animação. */
export async function settleResponses() {
  for (let turn = 0; turn < 20; turn += 1) {
    await act(async () => {
      await new Promise((resolve) => setImmediate(resolve));
      await vi.advanceTimersByTimeAsync(0);
    });
  }
}
