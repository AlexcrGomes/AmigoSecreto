import { zodResolver } from '@hookform/resolvers/zod';
import { useEffect, useRef, useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link, useNavigate } from 'react-router';
import { checkResetToken, resetPassword } from '../api/auth';
import { ApiError } from '../api/client';
import { AuthLayout } from '../components/AuthLayout';
import { Button, buttonClasses } from '../components/ui/Button';
import { Input } from '../components/ui/Input';
import { Notice } from '../components/ui/Notice';
import { Spinner } from '../components/ui/Spinner';
import { applyFieldErrors, errorMessage, TOO_MANY_ATTEMPTS } from '../lib/errors';
import { resetPasswordSchema, type ResetPasswordInput } from '../lib/schemas';

const INVALID_LINK =
  'Este link não vale mais. Pode ter vencido, já sido usado ou ter sido substituído por um pedido mais novo.';

type LinkState = { kind: 'checking' } | { kind: 'valid' } | { kind: 'invalid'; message: string };

/** Mensagem do limite com a espera, quando o servidor informa o `Retry-After`. */
function rateLimitMessage(error: ApiError): string {
  if (!error.retryAfter) return TOO_MANY_ATTEMPTS;
  const minutes = Math.max(1, Math.ceil(error.retryAfter / 60));
  return `Muitas tentativas. Tente novamente em ${minutes} ${minutes === 1 ? 'minuto' : 'minutos'}.`;
}

/** Por que o link não serve: 422 e sem token = link inválido; 429 = limite; o resto = o erro em si. */
function invalidMessage(error: unknown): string {
  if (error instanceof ApiError) {
    if (error.status === 422) return INVALID_LINK;
    if (error.status === 429) return rateLimitMessage(error);
  }
  return errorMessage(error);
}

/** Lê o token do fragmento (`#token=…`) e o apaga do endereço. */
function takeTokenFromHash(): string | null {
  const token = new URLSearchParams(window.location.hash.replace(/^#/, '')).get('token');
  if (window.location.hash) {
    window.history.replaceState(
      window.history.state,
      '',
      window.location.pathname + window.location.search,
    );
  }
  return token || null;
}

/** /redefinir-senha — define a nova senha com o link do e-mail; o token fica só em memória (R62). */
export function ResetPasswordPage() {
  const navigate = useNavigate();
  // O token só existe aqui, em memória: nunca é renderizado, gravado nem enviado por URL
  const [token, setToken] = useState<string | null>(null);
  const tokenRead = useRef<{ token: string | null } | null>(null);
  const [link, setLink] = useState<LinkState>({ kind: 'checking' });
  const [formError, setFormError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<ResetPasswordInput>({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: { password: '', confirmPassword: '' },
  });

  useEffect(() => {
    // Leitura única: o modo estrito roda o efeito duas vezes e o fragmento já terá sido apagado
    tokenRead.current ??= { token: takeTokenFromHash() };
    const token = tokenRead.current.token;
    setToken(token);
    if (!token) {
      setLink({ kind: 'invalid', message: INVALID_LINK });
      return;
    }
    let cancelled = false;
    checkResetToken(token).then(
      () => {
        if (!cancelled) setLink({ kind: 'valid' });
      },
      (error: unknown) => {
        if (!cancelled) setLink({ kind: 'invalid', message: invalidMessage(error) });
      },
    );
    return () => {
      cancelled = true;
    };
  }, []);

  const onSubmit = handleSubmit(async (data) => {
    if (!token) {
      setLink({ kind: 'invalid', message: INVALID_LINK });
      return;
    }
    setFormError(null);
    try {
      await resetPassword({ token, password: data.password });
      navigate('/entrar', { replace: true, state: { senhaRedefinida: true } });
    } catch (error) {
      if (error instanceof ApiError && error.status === 422) {
        setLink({ kind: 'invalid', message: INVALID_LINK });
        return;
      }
      if (error instanceof ApiError && error.fieldError('password')) {
        applyFieldErrors(error, setError, ['password']);
        return;
      }
      setFormError(invalidMessage(error));
    }
  });

  return (
    <AuthLayout>
      <h1 className="text-2xl font-extrabold tracking-tight text-text">Nova senha</h1>
      {link.kind === 'checking' && (
        <div className="mt-6 flex items-center gap-3 text-text-muted">
          <Spinner label="Conferindo o link" />
          <span>Conferindo o link…</span>
        </div>
      )}
      {link.kind === 'invalid' && (
        <div className="mt-6 flex flex-col gap-4">
          <Notice tone="danger" role="alert">
            {link.message}
          </Notice>
          <Link to="/esqueci-senha" className={buttonClasses('primary', true)}>
            Pedir um novo link
          </Link>
          <Link to="/entrar" className={buttonClasses('secondary', true)}>
            Voltar para entrar
          </Link>
        </div>
      )}
      {link.kind === 'valid' && (
        <form noValidate onSubmit={onSubmit} className="mt-6 flex flex-col gap-4">
          {formError && (
            <Notice tone="danger" role="alert">
              {formError}
            </Notice>
          )}
          <Input
            label="Nova senha"
            type="password"
            autoComplete="new-password"
            hint="De 8 a 64 caracteres"
            error={errors.password?.message}
            {...register('password')}
          />
          <Input
            label="Confirmar nova senha"
            type="password"
            autoComplete="new-password"
            error={errors.confirmPassword?.message}
            {...register('confirmPassword')}
          />
          <Button type="submit" loading={isSubmitting} fullWidth>
            Salvar nova senha
          </Button>
        </form>
      )}
    </AuthLayout>
  );
}
