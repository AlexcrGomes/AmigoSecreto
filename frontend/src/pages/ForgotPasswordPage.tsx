import { zodResolver } from '@hookform/resolvers/zod';
import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { Link } from 'react-router';
import { forgotPassword } from '../api/auth';
import { AuthLayout } from '../components/AuthLayout';
import { buttonClasses, Button } from '../components/ui/Button';
import { Input } from '../components/ui/Input';
import { Notice } from '../components/ui/Notice';
import { forgotPasswordSchema, type ForgotPasswordInput } from '../lib/schemas';

/** Mesmo texto para qualquer e-mail válido: não revela se a conta existe (FR-003). */
const SENT_NOTICE =
  'Se houver uma conta com esse e-mail, enviamos as instruções. O link vale por 30 minutos. Confira também a caixa de spam.';
const SEND_ERROR = 'Não foi possível enviar agora. Tente de novo.';

/** /esqueci-senha — pede o link de redefinição por e-mail (feature 006). */
export function ForgotPasswordPage() {
  const [sent, setSent] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const {
    register,
    handleSubmit,
    formState: { errors, isSubmitting },
  } = useForm<ForgotPasswordInput>({
    resolver: zodResolver(forgotPasswordSchema),
    defaultValues: { email: '' },
  });

  const onSubmit = handleSubmit(async (data) => {
    setFormError(null);
    try {
      await forgotPassword(data);
      setSent(true);
    } catch {
      setFormError(SEND_ERROR);
    }
  });

  return (
    <AuthLayout>
      <h1 className="text-2xl font-extrabold tracking-tight text-text">Esqueci minha senha</h1>
      {sent ? (
        <div className="mt-6 flex flex-col gap-4">
          <Notice tone="success">{SENT_NOTICE}</Notice>
          <Link to="/entrar" className={buttonClasses('secondary', true)}>
            Voltar para entrar
          </Link>
        </div>
      ) : (
        <>
          <p className="mt-2 text-text-muted">
            Informe o e-mail da sua conta e enviaremos um link para criar uma nova senha.
          </p>
          <form noValidate onSubmit={onSubmit} className="mt-6 flex flex-col gap-4">
            {formError && (
              <Notice tone="danger" role="alert">
                {formError}
              </Notice>
            )}
            <Input
              label="E-mail"
              type="email"
              inputMode="email"
              autoComplete="email"
              autoCapitalize="none"
              spellCheck={false}
              error={errors.email?.message}
              {...register('email')}
            />
            <Button type="submit" loading={isSubmitting} fullWidth>
              Enviar link
            </Button>
          </form>
          <p className="mt-6 text-center">
            <Link
              to="/entrar"
              className="inline-flex min-h-11 items-center font-semibold text-primary underline-offset-4 hover:underline"
            >
              Voltar para entrar
            </Link>
          </p>
        </>
      )}
    </AuthLayout>
  );
}
