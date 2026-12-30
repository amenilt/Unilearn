package tn.esprit.unilearn.cours;

import jakarta.persistence.*;

/**
 * Un cours UniLearn (table "course" : PostgreSQL dans Docker, H2 en local).
 * available = false : le cours est ferme (archive), on ne peut plus deposer de reclamation dessus.
 * servedBy : port de l'instance qui a repondu (non stocke, pour observer le round robin de Feign).
 */
@Entity
public class Course {

    @Id
    private Long id;
    private String title;
    private String description;
    private String teacherId;
    private boolean available;

    @Transient
    private String servedBy;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getTeacherId() { return teacherId; }
    public void setTeacherId(String teacherId) { this.teacherId = teacherId; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }
    /** Meme champ que le vrai MS1 (PUBLISHED / ARCHIVED), utilise par MS2 Quiz. Calcule, non stocke. */
    @Transient
    public String getStatus() { return available ? "PUBLISHED" : "ARCHIVED"; }
    public String getServedBy() { return servedBy; }
    public void setServedBy(String servedBy) { this.servedBy = servedBy; }
}
