-- The day depends on when the class runs, which Canvas may tell later. It is worked out from the sentence each time.
ALTER TABLE exams DROP COLUMN exam_date;

-- A tip written on a topic's page stays with that topic when its text changes. Others are matched again.
ALTER TABLE tips ADD COLUMN on_topic_page BOOLEAN NOT NULL DEFAULT FALSE;
