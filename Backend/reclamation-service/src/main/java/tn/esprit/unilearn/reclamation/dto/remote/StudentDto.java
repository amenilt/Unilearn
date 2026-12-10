package tn.esprit.unilearn.reclamation.dto.remote;

/**
 * DTO distant : reprend exactement les cles du JSON renvoye par MS-ETUDIANTS pour GET /api/students/{id}.
 * L'adresse est un objet JSON imbrique => un record imbrique.
 */
public record StudentDto(String id, String firstname, String lastname, String email, AddressDto address) {

    public record AddressDto(String street, String city, String zipCode) {}
}
