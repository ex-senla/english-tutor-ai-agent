-- support (модуль support): оптимистическая блокировка треда (issue #68)
ALTER TABLE support_thread ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
