-- student (модуль student): инвариант одного ACTIVE-урока (issue #73)
CREATE UNIQUE INDEX uq_lesson_student_active ON lesson (student_id) WHERE status = 'ACTIVE';
