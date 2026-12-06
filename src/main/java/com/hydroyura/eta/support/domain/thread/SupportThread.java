package com.hydroyura.eta.support.domain.thread;

import com.hydroyura.eta.support.api.support.AppendSupportMessage;
import com.hydroyura.eta.support.api.support.SupportAuthor;
import com.hydroyura.eta.support.api.support.SupportMessageValidationException;
import com.hydroyura.eta.support.api.support.SupportThreadClosedException;
import com.hydroyura.eta.support.api.support.SupportThreadId;
import com.hydroyura.eta.teacher.api.teacher.TeacherId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import lombok.Getter;
import org.jmolecules.ddd.annotation.AggregateRoot;
import org.jmolecules.ddd.annotation.Association;
import org.jmolecules.ddd.annotation.Identity;

@Getter
@AggregateRoot
public class SupportThread {

    @Identity
    private SupportThreadId id;

    @Association
    private TeacherId teacherId;

    private SupportThreadStatus status;

    private Instant createdAt;

    private Instant lastMessageAt;

    private final List<SupportMessage> messages = new ArrayList<>();

    private SupportThread() {
    }

    public static SupportThread open(SupportThreadId id, TeacherId teacherId, Instant createdAt) {
        Objects.requireNonNull(id, "SupportThreadId must not be null");
        Objects.requireNonNull(teacherId, "TeacherId must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");

        var thread = new SupportThread();
        thread.id = id;
        thread.teacherId = teacherId;
        thread.status = SupportThreadStatus.OPEN;
        thread.createdAt = createdAt;
        thread.lastMessageAt = null;
        return thread;
    }

    public static SupportThread reconstitute(SupportThreadId id, TeacherId teacherId, SupportThreadStatus status,
            Instant createdAt, Instant lastMessageAt, List<SupportMessage> messages) {
        var thread = open(id, teacherId, createdAt);
        thread.status = Objects.requireNonNull(status, "SupportThreadStatus must not be null");
        thread.lastMessageAt = lastMessageAt;
        thread.messages.addAll(messages);
        return thread;
    }

    /**
     * Переводит статус треда в {@link SupportThreadStatus#CLOSED}. Идемпотентная операция:
     * повторный вызов на уже закрытом треде присваивает то же значение и не меняет
     * {@code createdAt}, {@code lastMessageAt} и список сообщений.
     */
    public void close() {
        this.status = SupportThreadStatus.CLOSED;
    }

    public void appendMessage(SupportAuthor author, String text, Instant createdAt) {
        Objects.requireNonNull(author, "SupportAuthor must not be null");
        Objects.requireNonNull(text, "Text must not be null");
        Objects.requireNonNull(createdAt, "createdAt must not be null");

        if (text.isBlank()) {
            throw new SupportMessageValidationException("blank");
        }
        if (text.length() > AppendSupportMessage.MAX_MESSAGE_TEXT_LENGTH) {
            throw new SupportMessageValidationException(
                    "length " + text.length() + " > " + AppendSupportMessage.MAX_MESSAGE_TEXT_LENGTH);
        }
        if (this.status != SupportThreadStatus.OPEN) {
            throw new SupportThreadClosedException(this.id);
        }

        this.messages.add(new SupportMessage(SupportMessageId.generate(), author, text, createdAt));
        this.lastMessageAt = createdAt;
    }

    public List<SupportMessage> getMessages() {
        return Collections.unmodifiableList(messages);
    }
}
