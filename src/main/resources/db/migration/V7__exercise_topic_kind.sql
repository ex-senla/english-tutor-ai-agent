-- exercise: типизированная тема (issue #80)
-- topic_kind ∈ {'catalog', 'custom'}: существующая колонка topic хранит slug (catalog)
-- либо канонический текст «своей темы» (custom). Легаси display-строки становятся CustomTopic.
ALTER TABLE exercise ADD COLUMN topic_kind VARCHAR(16) NOT NULL DEFAULT 'custom';
