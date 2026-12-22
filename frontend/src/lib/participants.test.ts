import { describe, expect, it } from 'vitest';
import type { Participant } from '../api/groups';
import { groupByGuardian, initials } from './participants';

function account(userId: string, name: string): Participant {
  return { userId, name, organizer: false, confirmed: true, dependent: false, guardianName: null };
}

function dependent(userId: string, guardianName: string | null): Participant {
  return { ...account(userId, userId), dependent: true, guardianName };
}

/** Só os ids: `ana[lucas,bia]` é Ana com os dois dependentes. */
function layout(participants: Participant[], me?: string, mine: string[] = []): string[] {
  return groupByGuardian(participants, me, new Set(mine)).map(({ participant, dependents }) =>
    dependents.length === 0
      ? participant.userId
      : `${participant.userId}[${dependents.map((item) => item.userId).join(',')}]`,
  );
}

describe('groupByGuardian', () => {
  it('põe os dependentes sob o responsável e mantém a ordem de entrada', () => {
    const participants = [
      dependent('lucas', 'Ana'),
      account('bruno', 'Bruno'),
      account('ana', 'Ana'),
      dependent('davi', 'Bruno'),
      account('carla', 'Carla'),
      dependent('bia', 'Ana'),
    ];

    expect(layout(participants)).toEqual(['bruno[davi]', 'ana[lucas,bia]', 'carla']);
  });

  it('com responsáveis homônimos, não agrupa: o dependente fica na posição de entrada', () => {
    const participants = [
      account('ana-1', 'Ana'),
      dependent('lucas', 'Ana'),
      account('ana-2', 'Ana'),
    ];

    expect(layout(participants, 'bruno')).toEqual(['ana-1', 'lucas', 'ana-2']);
  });

  it('separa os dependentes do usuário da sessão dos de um homônimo dele', () => {
    const participants = [
      account('eu', 'Ana'),
      account('outra', 'Ana'),
      dependent('meu', 'Ana'),
      dependent('dela', 'Ana'),
    ];

    expect(layout(participants, 'eu', ['meu'])).toEqual(['eu[meu]', 'outra[dela]']);
  });

  it('com dois homônimos do usuário da sessão, só agrupa os dependentes dele', () => {
    const participants = [
      account('eu', 'Ana'),
      account('ana-2', 'Ana'),
      account('ana-3', 'Ana'),
      dependent('meu', 'Ana'),
      dependent('de-quem', 'Ana'),
    ];

    expect(layout(participants, 'eu', ['meu'])).toEqual(['eu[meu]', 'ana-2', 'ana-3', 'de-quem']);
  });

  it('um dependente com o mesmo nome do responsável não conta como homônimo', () => {
    const participants = [
      account('ana', 'Ana'),
      { ...dependent('filha', 'Ana'), name: 'Ana' },
      dependent('lucas', 'Ana'),
    ];

    expect(layout(participants)).toEqual(['ana[filha,lucas]']);
  });

  it('com o responsável ausente ou sem nome, mantém o dependente na lista', () => {
    const participants = [
      account('bruno', 'Bruno'),
      dependent('lucas', 'Ana'),
      dependent('bia', null),
    ];

    expect(layout(participants)).toEqual(['bruno', 'lucas', 'bia']);
  });
});

describe('initials', () => {
  it.each([
    ['Ana', 'A'],
    ['ana maria souza', 'AS'],
    ['  Élida   Reis ', 'ÉR'],
    ['🎁 Bia', '🎁B'],
    ['', ''],
  ])('%j vira %j', (name, expected) => {
    expect(initials(name)).toBe(expected);
  });
});
