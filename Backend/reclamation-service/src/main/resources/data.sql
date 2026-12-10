-- Donnees de demonstration chargees au demarrage (H2)
-- etu-001 et etu-002 existent dans MS-ETUDIANTS ; le cours 1 existe dans MS1-COURS (enseignant ens-010)
INSERT INTO claim (type, student_id, course_id, reference_id, subject, description, incident_date, status, priority, assigned_to, escalated, created_at, updated_at)
VALUES ('COURSE', 'etu-001', 1, 'COURSE-1', 'Note du quiz incorrecte', 'Ma note du quiz du chapitre 2 ne correspond pas a mes reponses.', CURRENT_DATE, 'OPEN', 'NORMAL', 'ens-010', FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
INSERT INTO claim (type, student_id, course_id, reference_id, subject, description, incident_date, status, priority, assigned_to, escalated, created_at, updated_at)
VALUES ('COURSE', 'etu-002', 1, 'COURSE-1', 'Lecon inaccessible', 'La lecon 3 affiche une erreur 404.', CURRENT_DATE, 'IN_PROGRESS', 'NORMAL', 'ens-010', FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP);
INSERT INTO claim_comment (author_id, comment_text, comment_date, claim_id)
VALUES ('ens-010', 'Nous verifions le lien de la lecon.', CURRENT_TIMESTAMP, 2);
