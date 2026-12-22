import { useId } from 'react';
import type { MyDependent, Participant } from '../../api/groups';
import { groupByGuardian, initials } from '../../lib/participants';
import { Card } from '../ui/Card';
import { IconCheck, IconClock, IconClose } from '../ui/icons';

interface ParticipantListProps {
  participants: Participant[];
  currentUserId: string | undefined;
  /** Os do usuário da sessão, para ligá-los a ele mesmo que haja homônimos. */
  myDependents: MyDependent[];
  /** Só para o organizador, com o grupo OPEN: mostra "Remover" nos demais participantes. */
  onRemove?: (participant: Participant) => void;
  /** Antes do sorteio: Confirmado/Pendente em cada pessoa e o resumo com a barra (FR-012). */
  showConfirmation?: boolean;
}

export function participantsLabel(count: number): string {
  return count === 1 ? '1 participante' : `${count} participantes`;
}

function count(total: number, one: string, many: string): string {
  return `${total} ${total === 1 ? one : many}`;
}

/** De quem são os dependentes, sempre por escrito: o quadro sozinho não chega a quem usa leitor de tela. */
function dependentsLabel(total: number, guardianName: string | null | undefined, mine: boolean) {
  if (mine) return total === 1 ? 'Seu dependente' : 'Seus dependentes';
  const label = total === 1 ? 'Dependente' : 'Dependentes';
  return guardianName ? `${label} de ${guardianName}` : label;
}

/**
 * Lista de participantes: quantas pessoas há no grupo, os nomes, quem organiza, os dependentes em um quadro
 * abaixo do responsável (feature 004) e, antes do sorteio, quem já confirmou — nunca quem tirou quem.
 */
export function ParticipantList({
  participants,
  currentUserId,
  myDependents,
  onRemove,
  showConfirmation = false,
}: ParticipantListProps) {
  const listId = useId();
  const total = participants.length;
  const confirmed = participants.filter((participant) => participant.confirmed).length;
  const dependentCount = participants.filter((participant) => participant.dependent).length;
  const myDependentIds = new Set(myDependents.map((dependent) => dependent.id));
  const rows = groupByGuardian(participants, currentUserId, myDependentIds);

  function renderParticipant(participant: Participant, nested = false) {
    const isMe = participant.userId === currentUserId;
    const removable = onRemove && !isMe && !participant.organizer;
    return (
      <div className="flex min-h-11 items-center gap-3">
        <span
          aria-hidden="true"
          className={`grid shrink-0 place-items-center rounded-full font-bold ${
            nested ? 'size-9 text-xs' : 'size-11 text-sm'
          } ${
            participant.dependent
              ? 'border border-gold-soft bg-surface text-accent-gold'
              : 'bg-primary/10 text-primary'
          }`}
        >
          {initials(participant.name)}
        </span>
        <div className="min-w-0 flex-1 break-words">
          <p className="leading-snug font-semibold text-text">
            {participant.name}
            {isMe && <span className="text-sm font-normal text-text-muted"> (você)</span>}
          </p>
          {/* Sem responsável inequívoco, o dependente fica fora dos quadros: o vínculo vai na linha */}
          {participant.dependent && !nested && (
            <p className="text-sm text-text-muted">
              {dependentsLabel(1, participant.guardianName, myDependentIds.has(participant.userId))}
            </p>
          )}
          {(showConfirmation || participant.organizer) && (
            <div className="flex flex-wrap items-center gap-x-2.5 text-sm font-semibold">
              {showConfirmation &&
                (participant.confirmed ? (
                  <span className="inline-flex items-center gap-1 text-success">
                    <IconCheck className="size-4" />
                    <span>Confirmado</span>
                  </span>
                ) : (
                  <span className="inline-flex items-center gap-1 text-text-muted">
                    <IconClock className="size-4" />
                    <span>Pendente</span>
                  </span>
                ))}
              {participant.organizer && <span className="text-primary">Organizador</span>}
            </div>
          )}
        </div>
        {removable && (
          <button
            type="button"
            aria-label={`Remover ${participant.name}`}
            title={`Remover ${participant.name}`}
            className="-mr-2.5 grid size-11 shrink-0 cursor-pointer place-items-center rounded-full text-text-muted transition-colors hover:bg-primary/10 hover:text-primary"
            onClick={() => onRemove(participant)}
          >
            <IconClose />
          </button>
        )}
      </div>
    );
  }

  return (
    <Card>
      <div className="flex items-center gap-3">
        <span
          aria-hidden="true"
          className="text-5xl leading-none font-extrabold tracking-tight text-primary tabular-nums"
        >
          {total}
        </span>
        <div className="min-w-0">
          <h2 className="text-lg leading-snug font-bold text-text">
            <span className="sr-only">{total}</span>{' '}
            {total === 1 ? 'pessoa no grupo' : 'pessoas no grupo'}
          </h2>
          <p className="text-sm text-text-muted">
            {participantsLabel(total - dependentCount)}
            {dependentCount > 0 && ` e ${count(dependentCount, 'dependente', 'dependentes')}`}
          </p>
        </div>
      </div>
      {showConfirmation && (
        <>
          <div aria-hidden="true" className="mt-4 h-2 overflow-hidden rounded-full bg-border">
            <div
              className="h-full rounded-full bg-accent-gold transition-[width]"
              style={{ width: `${total === 0 ? 0 : (confirmed / total) * 100}%` }}
            />
          </div>
          <div className="mt-2 flex flex-wrap justify-between gap-x-3 text-sm font-semibold">
            <p className="text-success">{count(confirmed, 'confirmado', 'confirmados')}</p>
            <p className="text-text-muted">{count(total - confirmed, 'pendente', 'pendentes')}</p>
          </div>
        </>
      )}
      <ul aria-label="Participantes" className="mt-4 divide-y divide-border border-t border-border">
        {rows.map(({ participant, dependents }) => {
          const labelId = `${listId}-${participant.userId}`;
          return (
            <li key={participant.userId} className="py-3 last:pb-0">
              {renderParticipant(participant)}
              {dependents.length > 0 && (
                <div className="mt-2.5 rounded-field border border-border bg-surface-muted px-3 py-2.5">
                  <p id={labelId} className="text-sm font-semibold break-words text-text-muted">
                    {dependentsLabel(
                      dependents.length,
                      participant.name,
                      participant.userId === currentUserId,
                    )}
                  </p>
                  <ul aria-labelledby={labelId} className="mt-1 flex flex-col gap-1">
                    {dependents.map((dependent) => (
                      <li key={dependent.userId}>{renderParticipant(dependent, true)}</li>
                    ))}
                  </ul>
                </div>
              )}
            </li>
          );
        })}
      </ul>
    </Card>
  );
}
