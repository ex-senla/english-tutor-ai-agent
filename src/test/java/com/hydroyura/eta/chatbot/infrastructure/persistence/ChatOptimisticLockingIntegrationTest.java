package com.hydroyura.eta.chatbot.infrastructure.persistence;

import com.hydroyura.eta.PostgresIntegrationTestBase;
import com.hydroyura.eta.chatbot.domain.chat.Chat;
import com.hydroyura.eta.chatbot.domain.chat.ChatId;
import com.hydroyura.eta.chatbot.domain.chat.ChatRepository;
import com.hydroyura.eta.chatbot.domain.chat.ChatState;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.DefaultTransactionDefinition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChatOptimisticLockingIntegrationTest extends PostgresIntegrationTestBase {

    @Autowired
    private ChatRepository repository;

    @Test
    void shouldIncrementChatVersionByOneOnUpdate() {
        var chat = Chat.ofDefaults(new ChatId(1L));
        repository.save(chat);

        var before = jdbcTemplate.queryForObject(
                "SELECT version FROM chat WHERE chat_id = ?", Long.class, 1L);

        var loaded = repository.findById(new ChatId(1L)).orElseThrow();
        loaded.updateState(ChatState.ACTIVE);
        repository.save(loaded);

        var after = jdbcTemplate.queryForObject(
                "SELECT version FROM chat WHERE chat_id = ?", Long.class, 1L);
        assertThat(after).isEqualTo(before + 1);
    }

    @Test
    void concurrentModificationShouldBeDetectedAsOptimisticLockingFailure() {
        repository.save(Chat.ofDefaults(new ChatId(2L)));

        var definition = new DefaultTransactionDefinition();
        definition.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        var statusA = transactionManager.getTransaction(definition);
        var snapshotA = repository.findById(new ChatId(2L)).orElseThrow();
        snapshotA.updateState(ChatState.ACTIVE);
        repository.save(snapshotA);

        var statusB = transactionManager.getTransaction(definition);
        var snapshotB = repository.findById(new ChatId(2L)).orElseThrow();
        snapshotB.updateState(ChatState.IN_LESSON);
        repository.save(snapshotB);
        transactionManager.commit(statusB);

        assertThatThrownBy(() -> transactionManager.commit(statusA))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }
}
