package com.hydroyura.eta.dictionary.infrastructure.persistence;

import com.hydroyura.eta.dictionary.api.dictionary.DictionaryId;
import com.hydroyura.eta.dictionary.domain.dictionary.Dictionary;
import com.hydroyura.eta.dictionary.domain.dictionary.DictionaryRepository;
import com.hydroyura.eta.dictionary.domain.dictionary.exception.DictionaryNotFoundException;
import com.hydroyura.eta.dictionary.domain.word.WordInfo;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JpaDictionaryRepository implements DictionaryRepository {

    private final DictionaryDataRepository dataRepository;

    private final DictionaryJpaMapper mapper = new DictionaryJpaMapper();

    private final EntityManager entityManager;

    public JpaDictionaryRepository(DictionaryDataRepository dataRepository, EntityManager entityManager) {
        this.dataRepository = dataRepository;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public Dictionary save(Dictionary dictionary) {
        var id = dictionary.getId().value();
        var existing = dataRepository.findWithWordInfos(id);
        if (existing.isEmpty()) {
            var entity = mapper.toEntity(dictionary);
            mapper.sync(entity, dictionary);
            entityManager.persist(entity);
        } else {
            var entity = existing.get();
            mapper.sync(entity, dictionary);
            // Корень DictionaryJpa не имеет изменяемых скалярных полей, а wordInfos — inverse
            // @OneToMany: мутация child (счётчики повторений) не пачкает корень, и @Version корня
            // не инкрементировался бы. Принудительно инкрементируем версию корня, чтобы retry-оркестратор
            // ловил OptimisticLockingFailureException и на child-мутациях (D10, issue #71).
            entityManager.lock(entity, LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        }
        return dictionary;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Dictionary> findById(DictionaryId id) {
        return dataRepository.findWithWordInfos(id.value()).map(mapper::toDomain);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WordInfo> findDueWords(DictionaryId dictionaryId, LocalDate dueDate) {
        Objects.requireNonNull(dictionaryId, "dictionaryId must not be null");
        Objects.requireNonNull(dueDate, "dueDate must not be null");
        var rows = dataRepository.findWithDueWords(dictionaryId.value(), dueDate);
        if (rows.isEmpty()) {
            throw new DictionaryNotFoundException(dictionaryId);
        }
        var words = new java.util.LinkedHashMap<Object, WordInfo>();
        for (var row : rows) {
            if (row.length < 2 || !(row[1] instanceof WordInfoJpa entity)) {
                continue;
            }
            words.putIfAbsent(entity.getId(), mapper.toDomainWord(entity));
        }
        return words.values().stream()
                .filter(word -> word.getNextReviewAt() != null && !word.getNextReviewAt().isAfter(dueDate))
                .sorted(DUE_WORD_ORDER)
                .toList();
    }

    private static final Comparator<WordInfo> DUE_WORD_ORDER = Comparator
            .comparing(WordInfo::getNextReviewAt)
            .thenComparing(word -> word.getWord().value(), String.CASE_INSENSITIVE_ORDER)
            .thenComparing(word -> word.getWord().value())
            .thenComparing(word -> word.getId().value());
}
