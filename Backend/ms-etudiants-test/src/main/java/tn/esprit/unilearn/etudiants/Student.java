package tn.esprit.unilearn.etudiants;

import jakarta.persistence.*;

/** Un etudiant (table "student"), avec une adresse imbriquee (@Embedded -> objet JSON dans l'objet JSON). */
@Entity
public class Student {

    @Id
    private String id;
    private String firstname;
    private String lastname;
    private String email;

    @Embedded
    private Address address;

    @Embeddable
    public static class Address {
        private String street;
        private String city;
        private String zipCode;

        public String getStreet() { return street; }
        public void setStreet(String street) { this.street = street; }
        public String getCity() { return city; }
        public void setCity(String city) { this.city = city; }
        public String getZipCode() { return zipCode; }
        public void setZipCode(String zipCode) { this.zipCode = zipCode; }
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public String getFirstname() { return firstname; }
    public void setFirstname(String firstname) { this.firstname = firstname; }
    public String getLastname() { return lastname; }
    public void setLastname(String lastname) { this.lastname = lastname; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public Address getAddress() { return address; }
    public void setAddress(Address address) { this.address = address; }
}
