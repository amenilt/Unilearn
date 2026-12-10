package tn.esprit.unilearn.reclamation.entity;

/** Priorite de traitement, calculee automatiquement selon le type et le contexte. */
public enum ClaimPriority {
    LOW, NORMAL, HIGH, URGENT;

    /** La plus haute des deux priorites. */
    public ClaimPriority max(ClaimPriority other) {
        return other != null && other.ordinal() > ordinal() ? other : this;
    }
}
