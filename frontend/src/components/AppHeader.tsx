import { Link, useLocation } from 'react-router';
import { useAuth } from '../auth/AuthProvider';
import { Brand } from './Brand';
import { IconBell } from './ui/icons';

/**
 * Cabeçalho compacto do celular (research R56): a marca, que leva para "Meus grupos", e, com sessão, o
 * sino dos avisos (R88 da 007). O resto da navegação e o "Sair" ficam na AppNavigation.
 */
export function AppHeader() {
  const { status } = useAuth();
  const { pathname } = useLocation();
  const active = pathname === '/avisos';
  return (
    <header className="sticky top-0 z-30 px-4 pt-[max(0.75rem,env(safe-area-inset-top))]">
      <div className="surface-glass mx-auto flex min-h-14 w-full max-w-md items-center justify-between rounded-control px-3">
        <Link to="/" aria-label="Amigo Secreto" className="inline-flex min-h-11 items-center">
          <Brand />
        </Link>
        {status === 'authenticated' && (
          <Link
            to="/avisos"
            aria-label="Avisos"
            aria-current={active ? 'page' : undefined}
            className={`grid size-11 place-items-center rounded-full ${active ? 'bg-primary-fill text-on-primary' : 'text-accent-gold'}`}
          >
            <IconBell className="size-6" />
          </Link>
        )}
      </div>
    </header>
  );
}
