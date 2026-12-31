package com.unilearn.ms1.courses.client;

/** JSON returned by ms-etudiants for GET /api/students/{id}. */
public record StudentDto(String id, String firstname, String lastname, String email, AddressDto address) {

    public record AddressDto(String street, String city, String zipCode) {
    }
}
