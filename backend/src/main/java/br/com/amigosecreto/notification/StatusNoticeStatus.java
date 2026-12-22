package br.com.amigosecreto.notification;

/** Situação de um aviso na fila (data-model.md da 007). */
public enum StatusNoticeStatus {
    PENDING,
    SENDING,
    SENT,
    /** A pessoa não tem nenhum canal ligado. */
    SKIPPED,
    FAILED
}
