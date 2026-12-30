-- Cours de demonstration (ignores s'ils existent deja : continue-on-error dans Docker)
INSERT INTO course (id, title, description, teacher_id, available) VALUES (1, 'Architecture web distribuee', 'Microservices, Eureka, Gateway, Feign', 'ens-010', true);
INSERT INTO course (id, title, description, teacher_id, available) VALUES (2, 'Spring Boot avance', 'JPA, securite, tests', 'ens-011', true);
INSERT INTO course (id, title, description, teacher_id, available) VALUES (3, 'Java EE (archive)', 'Ancien cours, ferme', 'ens-012', false);
