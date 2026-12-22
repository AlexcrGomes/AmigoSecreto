import { useEffect, useState } from 'react';

/** Fases da revelação (feature 008, data-model.md). */
export type RevealPhase = 'hidden' | 'suspense' | 'opening' | 'shown';

/** Suspense mínimo, mesmo com o resultado já disponível. */
export const SUSPENSE_MS = 900;
/** Da abertura do presente até tudo parar; as animações do index.css terminam antes disso. */
export const OPENING_MS = 1800;

export interface RevealInput {
  /** A pessoa pediu para revelar e a busca não falhou. */
  active: boolean;
  /** O resultado chegou. */
  ready: boolean;
  reducedMotion: boolean;
}

type Step = 'suspense' | 'elapsed' | 'done';

/**
 * Em que fase da revelação o cartão está. Os prazos são temporizadores, e não `animationend`, para o
 * nome aparecer mesmo se a animação não rodar (research R92). Não recebe o nome de ninguém.
 */
export function useReveal({ active, ready, reducedMotion }: RevealInput): RevealPhase {
  const [run, setRun] = useState<{ active: boolean; step: Step }>({ active, step: 'suspense' });

  if (run.active !== active) {
    // Cada "Revelar" (ou nova tentativa) recomeça do suspense
    setRun({ active, step: 'suspense' });
  } else if (active && ready && reducedMotion && run.step !== 'done') {
    setRun({ active, step: 'done' });
  }

  const phase = phaseOf(active, ready, reducedMotion, run.step);
  const waiting = active && !reducedMotion && run.step === 'suspense';
  const opening = phase === 'opening';

  useEffect(() => {
    if (!waiting) return;
    const timer = window.setTimeout(() => setRun({ active: true, step: 'elapsed' }), SUSPENSE_MS);
    return () => window.clearTimeout(timer);
  }, [waiting]);

  useEffect(() => {
    if (!opening) return;
    const timer = window.setTimeout(() => setRun({ active: true, step: 'done' }), OPENING_MS);
    return () => window.clearTimeout(timer);
  }, [opening]);

  return phase;
}

function phaseOf(active: boolean, ready: boolean, reducedMotion: boolean, step: Step): RevealPhase {
  if (!active) return 'hidden';
  if (step === 'done') return 'shown';
  if (!ready) return 'suspense';
  if (reducedMotion) return 'shown';
  return step === 'elapsed' ? 'opening' : 'suspense';
}
