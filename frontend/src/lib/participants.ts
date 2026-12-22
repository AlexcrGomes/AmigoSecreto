import type { Participant } from '../api/groups';

export interface ParticipantRow {
  participant: Participant;
  /** Dependentes deste participante, na ordem de entrada. */
  dependents: Participant[];
}

/**
 * Põe cada dependente sob o responsável, mantendo a ordem de entrada. A API só dá o nome do responsável, e
 * nomes se repetem: sem um responsável inequívoco, o dependente fica na própria posição, sem agrupar.
 */
export function groupByGuardian(
  participants: Participant[],
  currentUserId: string | undefined,
  myDependentIds: ReadonlySet<string>,
): ParticipantRow[] {
  const accounts = participants.filter((participant) => !participant.dependent);

  function guardianIdOf(dependent: Participant): string | undefined {
    const candidates = accounts.filter((account) =>
      myDependentIds.has(dependent.userId)
        ? account.userId === currentUserId
        : // Os do usuário da sessão são todos conhecidos: os demais só podem ser de outra pessoa
          account.userId !== currentUserId && account.name === dependent.guardianName,
    );
    return candidates.length === 1 ? candidates[0]?.userId : undefined;
  }

  const rows: ParticipantRow[] = [];
  const dependentsOf = new Map<string, Participant[]>(
    accounts.map((account) => [account.userId, []]),
  );
  for (const participant of participants) {
    const guardianId = participant.dependent ? guardianIdOf(participant) : undefined;
    const siblings = guardianId === undefined ? undefined : dependentsOf.get(guardianId);
    if (siblings) {
      siblings.push(participant);
    } else {
      rows.push({ participant, dependents: dependentsOf.get(participant.userId) ?? [] });
    }
  }
  return rows;
}

/** Iniciais do primeiro e do último nome, para o círculo ao lado do nome. */
export function initials(name: string): string {
  const words = name.trim().split(/\s+/);
  const letters = words.length > 1 ? [words[0], words.at(-1)] : words;
  // Array.from separa por caractere: um nome que começa com emoji não é cortado ao meio
  return letters
    .map((word) => Array.from(word ?? '')[0] ?? '')
    .join('')
    .toLocaleUpperCase('pt-BR');
}
