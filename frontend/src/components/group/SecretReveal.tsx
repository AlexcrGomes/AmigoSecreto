import type { RevealPhase } from '../../hooks/useReveal';
import { Spinner } from '../ui/Spinner';

const CONFETTI = Array.from({ length: 16 }, (_, index) => index);

interface SecretRevealProps {
  phase: RevealPhase;
  reducedMotion: boolean;
  /** Só entra na página na abertura do presente (feature 008, R94). */
  name: string | undefined;
  /** Lido antes do nome por leitores de tela: "Seu amigo secreto é" ou "Lucas tirou". */
  announcement: string;
}

/**
 * O palco da revelação: pontos, presente balançando, presente abrindo com confetes e, no fim, só o
 * nome. As classes de animação saem em `shown`, senão o navegador as repetiria ao voltar de uma aba
 * escondida (R92).
 */
export function SecretReveal({ phase, reducedMotion, name, announcement }: SecretRevealProps) {
  const suspense = phase === 'suspense';
  const opening = phase === 'opening';
  const revealed = opening || phase === 'shown';

  return (
    <div className="relative my-4 flex min-h-28 items-center justify-center">
      {phase === 'hidden' && (
        <p className="text-3xl font-bold tracking-widest text-text-muted" aria-label="Nome oculto">
          ••••••
        </p>
      )}
      {suspense && reducedMotion && <Spinner label="Revelando" className="size-8 text-primary" />}
      {suspense && !reducedMotion && <span role="status" aria-label="Revelando" />}
      {(suspense || opening) && !reducedMotion && (
        // Vai até as bordas do cartão (p-5) e o topo dele, passando pelo título, e corta o resto
        <div
          aria-hidden="true"
          className="pointer-events-none absolute -inset-x-5 -inset-y-16 flex items-center justify-center overflow-hidden"
        >
          <Gift opening={opening} />
          {opening && (
            <div data-testid="confetti" className="confetti">
              {CONFETTI.map((piece) => (
                <span key={piece} />
              ))}
            </div>
          )}
        </div>
      )}
      {/* Sempre montada: uma região criada já com texto pode não ser anunciada (R94) */}
      <div aria-live="polite" aria-atomic="true" className="relative min-w-0">
        {revealed && name !== undefined && (
          <p
            className={`text-3xl font-extrabold wrap-anywhere text-primary ${opening ? 'reveal-name' : ''}`}
          >
            <span className="sr-only">{announcement} </span>
            {name}
          </p>
        )}
      </div>
    </div>
  );
}

function Gift({ opening }: { opening: boolean }) {
  return (
    <svg
      data-testid="gift"
      viewBox="0 0 96 96"
      className={`size-24 overflow-visible ${opening ? 'gift-open' : 'gift-shake'}`}
    >
      <g>
        <rect x="16" y="42" width="64" height="46" rx="6" className="fill-primary" />
        <rect x="42" y="42" width="12" height="46" className="fill-gold-soft" />
      </g>
      <g className="gift-lid">
        <path
          d="M48 26C40 8 20 8 24 20c2 6 14 7 24 6Zm0 0C56 8 76 8 72 20c-2 6-14 7-24 6Z"
          className="fill-gold-soft stroke-accent-gold"
          strokeWidth="2"
          strokeLinejoin="round"
        />
        <rect x="10" y="26" width="76" height="18" rx="5" className="fill-primary-hover" />
        <rect x="42" y="26" width="12" height="18" className="fill-gold-soft" />
      </g>
    </svg>
  );
}
