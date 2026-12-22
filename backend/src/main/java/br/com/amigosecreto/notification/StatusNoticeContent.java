package br.com.amigosecreto.notification;

import java.util.UUID;

/**
 * O que o aviso diz (contracts/notifications.md da 007): só o tipo da mudança e o grupo. Nunca quem tirou
 * quem, quem saiu ou listas de desejos (FR-007).
 */
public record StatusNoticeContent(String subject, String groupName, String message, String path) {

    public static StatusNoticeContent of(StatusNoticeType type, UUID groupId, String groupName) {
        String path = "/grupos/" + groupId;
        return switch (type) {
            case DRAWN ->
                new StatusNoticeContent(
                        "O sorteio foi realizado — Amigo Secreto",
                        groupName,
                        "O sorteio foi realizado! Abra o grupo para ver quem você tirou.",
                        path);
            case DRAW_UNDONE ->
                new StatusNoticeContent(
                        "O sorteio foi desfeito — Amigo Secreto",
                        groupName,
                        "O sorteio foi desfeito porque alguém saiu. Aguarde um novo sorteio.",
                        path);
            case FINISHED ->
                new StatusNoticeContent(
                        "Um grupo foi finalizado — Amigo Secreto",
                        groupName,
                        "O evento aconteceu e o grupo foi finalizado.",
                        path);
        };
    }
}
