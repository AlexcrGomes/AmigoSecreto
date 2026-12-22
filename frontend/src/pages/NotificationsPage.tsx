import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  getNotificationSettings,
  saveStatusEmail,
  type NotificationSettings,
} from '../api/notifications';
import { Button } from '../components/ui/Button';
import { Card } from '../components/ui/Card';
import { Notice } from '../components/ui/Notice';
import { Spinner } from '../components/ui/Spinner';
import { Switch } from '../components/ui/Switch';
import { errorMessage } from '../lib/errors';

const SETTINGS_KEY = ['notification-settings'] as const;

/** /avisos — como a pessoa é avisada das mudanças de status dos seus grupos (feature 007). */
export function NotificationsPage() {
  const settings = useQuery({
    queryKey: SETTINGS_KEY,
    queryFn: ({ signal }) => getNotificationSettings(signal),
  });

  return (
    <div className="mx-auto flex max-w-xl flex-col gap-4 py-6 md:py-4">
      <div>
        <h1 className="text-2xl font-extrabold tracking-tight text-text">Avisos</h1>
        <p className="mt-2 text-text-muted">
          Saiba quando o sorteio for realizado ou desfeito e quando um grupo for finalizado.
        </p>
      </div>
      {settings.isPending && (
        <div role="status" className="flex items-center gap-2 text-text-muted">
          <Spinner />
          Carregando…
        </div>
      )}
      {settings.isError && (
        <>
          <Notice tone="danger" role="alert">
            {errorMessage(settings.error)}
          </Notice>
          <Button variant="secondary" onClick={() => void settings.refetch()}>
            Tentar de novo
          </Button>
        </>
      )}
      {settings.data &&
        (settings.data.emailAvailable ? (
          <EmailSection settings={settings.data} />
        ) : (
          <Notice>Os avisos não estão disponíveis no momento.</Notice>
        ))}
    </div>
  );
}

function EmailSection({ settings }: { settings: NotificationSettings }) {
  const queryClient = useQueryClient();
  const save = useMutation({
    mutationFn: saveStatusEmail,
    onSuccess: (saved) => queryClient.setQueryData(SETTINGS_KEY, saved),
  });
  // Enquanto salva mostra a escolha; se falhar, volta sozinho ao valor do servidor
  const checked = save.isPending ? save.variables : settings.statusEmailEnabled;

  return (
    <Card aria-labelledby="avisos-email">
      <h2 id="avisos-email" className="mb-2 text-lg font-bold text-text">
        Por e-mail
      </h2>
      <Switch
        label="Receber avisos de status por e-mail"
        hint="Os e-mails de segurança da conta continuam."
        checked={checked}
        disabled={save.isPending}
        onChange={(enabled) => save.mutate(enabled)}
      />
      {save.isError && (
        <Notice tone="danger" role="alert" className="mt-4">
          {errorMessage(save.error)}
        </Notice>
      )}
    </Card>
  );
}
