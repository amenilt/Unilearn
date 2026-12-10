package tn.esprit.unilearn.etudiants;

/** Un etudiant, avec une adresse imbriquee (objet JSON dans l'objet JSON). */
public record Student(String id, String firstname, String lastname, String email, Address address) {

    public record Address(String street, String city, String zipCode) {}
}
