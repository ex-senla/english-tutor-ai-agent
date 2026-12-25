package com.hydroyura.eta.exercise.infrastructure.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface ExerciseFeedbackDataRepository extends JpaRepository<ExerciseFeedbackJpa, UUID> {

    @Modifying
    @Query(value = """
            INSERT INTO exercise_feedback (exercise_id, teacher_id, rating, rated_at)
            VALUES (:exerciseId, :teacherId, :rating, :ratedAt)
            ON CONFLICT (exercise_id) DO UPDATE
            SET teacher_id = EXCLUDED.teacher_id,
                rating = EXCLUDED.rating,
                rated_at = EXCLUDED.rated_at
            """, nativeQuery = true)
    int upsert(@Param("exerciseId") UUID exerciseId, @Param("teacherId") UUID teacherId,
            @Param("rating") String rating, @Param("ratedAt") OffsetDateTime ratedAt);

    @Query(value = """
            SELECT f.exercise_id AS exercise_id,
                   e.topic_kind AS topic_kind,
                   e.topic AS topic,
                   e.exercise_type AS exercise_type,
                   f.rated_at AS rated_at,
                   COUNT(*) OVER () AS total_bad
            FROM exercise_feedback f
            JOIN exercise e ON e.id = f.exercise_id
            WHERE f.rating = :rating
            ORDER BY f.rated_at DESC, f.exercise_id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<BadRow> findRecentByRating(@Param("rating") String rating, @Param("limit") int limit);

    @Query(value = """
            SELECT e.topic_kind AS topic_kind,
                   e.topic AS topic,
                   e.exercise_type AS exercise_type,
                   SUM(CASE WHEN f.rating = 'GOOD' THEN 1 ELSE 0 END) AS good,
                   SUM(CASE WHEN f.rating = 'BAD' THEN 1 ELSE 0 END) AS bad
            FROM exercise_feedback f
            JOIN exercise e ON e.id = f.exercise_id
            GROUP BY e.topic_kind, e.topic, e.exercise_type
            """, nativeQuery = true)
    List<AggregateRow> aggregateByTopicAndType();

    interface BadRow {

        UUID getExerciseId();

        String getTopicKind();

        String getTopic();

        String getExerciseType();

        Instant getRatedAt();

        long getTotalBad();
    }

    interface AggregateRow {

        String getTopicKind();

        String getTopic();

        String getExerciseType();

        long getGood();

        long getBad();
    }
}
