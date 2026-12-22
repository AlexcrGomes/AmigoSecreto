import type { MyDependent, Participant } from '../../api/groups';
import { groupByGuardian } from '../../lib/participants';
import { Badge } from '../ui/Badge';
import { Button } from '../ui/Button';
import { Card } from '../ui/Card';

interface ParticipantListProps {
  participants: Participant[];
  currentUserId: string | undefined;
  /** Os do usuário da sessão, para ligá-los a ele mesmo que haja homônimos. */
  myDependents: MyDependent[];
  /** Só para o organizador, com o grupo OPEN: mostra "Remover" nos demais participantes. */
  onRemove?: (participant: Participant) => void;
  /** Antes do sorteio: selos Confirmado/Pendente e "N de M confirmados" (FR-012). */
  showConfirmation?: boolean;
}

export function participantsLabel(count: number): string {
  return count === 1 ? '1 participante' : `${count} participantes`;
}

/** De quem é o dependente, sempre por escrito: o recuo sozinho não chega a quem usa leitor de tela. */
function guardianLabel(dependent: Participant, mine: boolean): string {
  if (mine) return 'Seu dependente';
  return dependent.guardianName ? `Dependente de ${dependent.guardianName}` : 'Dependente';
}

/**
 * Lista de participantes: nomes, o selo do organizador, os dependentes logo abaixo do responsável (feature 004)
 * e, antes do sorteio, quem já confirmou — nunca quem tirou quem.
 */
export function ParticipantList({
  participants,
  currentUserId,
  myDependents,
  onRemove,
  showConfirmation = false,
}: ParticipantListProps) {
  const confirmed = participants.filter((participant) => participant.confirmed).length;
  const myDependentIds = new Set(myDependents.map((dependent) => dependent.id));
  const rows = groupByGuardian(participants, currentUserId, myDependentIds);

  function renderParticipant(participant: Participant) {
    const isMe = participant.userId === currentUserId;
    const removable = onRemove && !isMe && !participant.organizer;
    return (
      // Sem espaço para o nome (8rem), os selos e o botão descem para a linha de baixo
      <div className="flex min-h-11 flex-wrap items-center justify-between gap-x-3 gap-y-1 py-2">
        <div className="min-w-0 flex-[1_1_8rem] break-words">
          <p className="text-text">
            {participant.name}
            {isMe && <span className="text-text-muted"> (você)</span>}
          </p>
          {participant.dependent && (
            <p className="text-sm text-text-muted">
              {guardianLabel(participant, myDependentIds.has(participant.userId))}
            </p>
          )}
        </div>
        <div className="flex flex-wrap items-center gap-2">
          {participant.organizer && <Badge tone="primary">Organizador</Badge>}
          {showConfirmation &&
            (participant.confirmed ? (
              <Badge tone="success">Confirmado</Badge>
            ) : (
              <Badge>Pendente</Badge>
            ))}
          {removable && (
            <Button
              variant="ghost"
              aria-label={`Remover ${participant.name}`}
              onClick={() => onRemove(participant)}
            >
              Remover
            </Button>
          )}
        </div>
      </div>
    );
  }

  return (
    <Card>
      <h2 className="text-lg font-semibold text-text">{participantsLabel(participants.length)}</h2>
      {showConfirmation && (
        <p className="mt-1 text-sm text-text-muted">
          {confirmed} de {participants.length} confirmados
        </p>
      )}
      <ul aria-label="Participantes" className="mt-3 divide-y divide-border">
        {rows.map(({ participant, dependents }) => (
          <li key={participant.userId}>
            {renderParticipant(participant)}
            {dependents.length > 0 && (
              <ul
                aria-label={`Dependentes de ${participant.name}`}
                className="mb-3 ml-1 border-l-2 border-accent-gold pl-3"
              >
                {dependents.map((dependent) => (
                  <li key={dependent.userId}>{renderParticipant(dependent)}</li>
                ))}
              </ul>
            )}
          </li>
        ))}
      </ul>
    </Card>
  );
}
