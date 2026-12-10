package tn.esprit.unilearn.cours;

/**
 * Un cours UniLearn.
 * available = false : le cours est ferme (archive), on ne peut plus deposer de reclamation dessus.
 * servedBy : port de l'instance qui a repondu (pour observer le round robin de Feign).
 */
public record Course(Long id, String title, String description, String teacherId,
                     boolean available, String servedBy) {

    public Course withAvailable(boolean value) {
        return new Course(id, title, description, teacherId, value, servedBy);
    }

    public Course servedBy(String port) {
        return new Course(id, title, description, teacherId, available, port);
    }
}
