import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import type { MyDependent, Participant } from '../../api/groups';
import { ParticipantList } from './ParticipantList';

const LONG_NAME = 'Maria Aparecida Fernandes de Albuquerque Cavalcanti';

const ANA: Participant = { userId: 'ana', name: 'Ana', organizer: true, confirmed: true };
const MARIA: Participant = { userId: 'maria', name: LONG_NAME, organizer: false, confirmed: true };
const LUCAS: Participant = {
  userId: 'lucas',
  name: 'Lucas',
  organizer: false,
  confirmed: false,
  dependent: true,
  guardianName: LONG_NAME,
};
const BIA: Participant = { ...LUCAS, userId: 'bia', name: 'Bia', guardianName: 'Ana' };
const MY_BIA: MyDependent = {
  id: 'bia',
  name: 'Bia',
  confirmed: false,
  wishlist: { items: [], maxItems: 5, editable: true },
  exitRequest: null,
};

describe('ParticipantList', () => {
  it('mostra o dependente sob o responsável, com o nome dele por extenso e sem truncar', () => {
    render(
      <ParticipantList
        participants={[LUCAS, ANA, MARIA]}
        currentUserId="ana"
        myDependents={[]}
        onRemove={vi.fn()}
        showConfirmation
      />,
    );

    const nested = screen.getByRole('list', { name: `Dependentes de ${LONG_NAME}` });
    expect(within(nested).getByText('Lucas')).toBeInTheDocument();
    const guardian = within(nested).getByText(`Dependente de ${LONG_NAME}`);
    // O jsdom não calcula o layout: basta que nada entre o texto e a lista o corte em uma linha
    for (let node: HTMLElement | null = guardian; node; node = node.parentElement) {
      expect(node).not.toHaveClass('truncate');
      expect(node.className).not.toMatch(/line-clamp|overflow-hidden|whitespace-nowrap/);
    }
    expect(guardian.parentElement).toHaveClass('break-words');
  });

  it('chama de "Seu dependente" o do usuário da sessão, mesmo com um homônimo no grupo', () => {
    const otherAna = { ...MARIA, userId: 'outra', name: 'Ana' };
    const davi = { ...BIA, userId: 'davi', name: 'Davi' };
    render(
      <ParticipantList
        participants={[otherAna, ANA, BIA, davi]}
        currentUserId="ana"
        myDependents={[MY_BIA]}
      />,
    );

    const [ofOther, mine] = screen.getAllByRole('list', { name: 'Dependentes de Ana' });
    expect(ofOther).toHaveTextContent('DaviDependente de Ana');
    expect(mine).toHaveTextContent('BiaSeu dependente');
  });

  it('sem saber qual homônimo é o responsável, não agrupa e mantém o vínculo por escrito', () => {
    const anas = [ANA, { ...MARIA, userId: 'outra', name: 'Ana' }];
    render(
      <ParticipantList participants={[...anas, BIA]} currentUserId="bruno" myDependents={[]} />,
    );

    expect(screen.queryByRole('list', { name: /Dependentes de/ })).not.toBeInTheDocument();
    expect(screen.getByText('Dependente de Ana')).toBeInTheDocument();
  });

  it('agrupar não muda a contagem, os selos nem o Remover', async () => {
    const onRemove = vi.fn();
    render(
      <ParticipantList
        participants={[ANA, MARIA, LUCAS, BIA]}
        currentUserId="ana"
        myDependents={[MY_BIA]}
        onRemove={onRemove}
        showConfirmation
      />,
    );

    expect(screen.getByRole('heading', { name: '4 participantes' })).toBeInTheDocument();
    expect(screen.getByText('2 de 4 confirmados')).toBeInTheDocument();
    expect(screen.getAllByText('Confirmado')).toHaveLength(2);
    expect(screen.getAllByText('Pendente')).toHaveLength(2);
    expect(screen.queryByRole('button', { name: 'Remover Ana' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: `Remover ${LONG_NAME}` })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Remover Bia' })).toBeInTheDocument();

    await userEvent.click(screen.getByRole('button', { name: 'Remover Lucas' }));
    expect(onRemove).toHaveBeenCalledExactlyOnceWith(LUCAS);
  });
});
