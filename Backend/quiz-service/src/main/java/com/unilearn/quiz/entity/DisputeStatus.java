package com.unilearn.quiz.entity;

/** Cycle de vie d'une contestation de note : OPEN -> ACCEPTED | REJECTED (decision prise dans MS3). */
public enum DisputeStatus {
    OPEN,
    ACCEPTED,
    REJECTED
}
