CREATE TABLE quizzes (
    id BIGSERIAL PRIMARY KEY,
    course_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(2000),
    status VARCHAR(20) NOT NULL,
    created_by VARCHAR(200) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_quizzes_course_status ON quizzes (course_id, status);
CREATE INDEX ix_quizzes_created_by ON quizzes (created_by);

CREATE TABLE quiz_questions (
    id BIGSERIAL PRIMARY KEY,
    quiz_id BIGINT NOT NULL REFERENCES quizzes (id) ON DELETE CASCADE,
    prompt VARCHAR(1000) NOT NULL,
    topic VARCHAR(120) NOT NULL,
    points INTEGER NOT NULL CHECK (points > 0),
    display_order INTEGER NOT NULL
);

CREATE INDEX ix_quiz_questions_quiz_order ON quiz_questions (quiz_id, display_order);

CREATE TABLE quiz_options (
    id BIGSERIAL PRIMARY KEY,
    question_id BIGINT NOT NULL REFERENCES quiz_questions (id) ON DELETE CASCADE,
    option_text VARCHAR(500) NOT NULL,
    is_correct BOOLEAN NOT NULL
);

CREATE INDEX ix_quiz_options_question ON quiz_options (question_id);

CREATE TABLE quiz_attempts (
    id BIGSERIAL PRIMARY KEY,
    quiz_id BIGINT NOT NULL REFERENCES quizzes (id) ON DELETE RESTRICT,
    student_id VARCHAR(200) NOT NULL,
    score_percent DOUBLE PRECISION NOT NULL,
    earned_points INTEGER NOT NULL,
    possible_points INTEGER NOT NULL,
    submitted_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_quiz_attempts_student_submitted ON quiz_attempts (student_id, submitted_at);
CREATE INDEX ix_quiz_attempts_quiz_submitted ON quiz_attempts (quiz_id, submitted_at);

CREATE TABLE quiz_attempt_answers (
    id BIGSERIAL PRIMARY KEY,
    attempt_id BIGINT NOT NULL REFERENCES quiz_attempts (id) ON DELETE CASCADE,
    question_id BIGINT NOT NULL REFERENCES quiz_questions (id) ON DELETE RESTRICT,
    selected_option_id BIGINT NOT NULL REFERENCES quiz_options (id) ON DELETE RESTRICT,
    is_correct BOOLEAN NOT NULL,
    points_awarded INTEGER NOT NULL
);

CREATE INDEX ix_quiz_attempt_answers_attempt ON quiz_attempt_answers (attempt_id);
