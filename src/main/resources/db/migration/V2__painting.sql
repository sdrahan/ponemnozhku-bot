ALTER TABLE day_habit ADD COLUMN parts VARCHAR(60) NULL COMMENT 'Parts of the picture this habit paints, fixed for the day';
ALTER TABLE day_message ADD COLUMN picture VARCHAR(80) NULL COMMENT 'What the picture in the chat shows; NULL if there is none';
