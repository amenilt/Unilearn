-- Etudiants de demonstration (ignores s'ils existent deja : continue-on-error dans Docker)
INSERT INTO student (id, firstname, lastname, email, street, city, zip_code) VALUES ('etu-001', 'Mohamed', 'Rhouma', 'mohamed.rhouma@esprit.tn', 'Avenue Habib Bourguiba', 'Tunis', '1001');
INSERT INTO student (id, firstname, lastname, email, street, city, zip_code) VALUES ('etu-002', 'Ameni', 'Ltaifi', 'ameni.ltaifi@esprit.tn', 'Rue de Marseille', 'Ariana', '2080');
INSERT INTO student (id, firstname, lastname, email, street, city, zip_code) VALUES ('etu-003', 'Akrem', 'Jouini', 'akrem.jouini@esprit.tn', 'Avenue de la Liberte', 'Ben Arous', '2013');
