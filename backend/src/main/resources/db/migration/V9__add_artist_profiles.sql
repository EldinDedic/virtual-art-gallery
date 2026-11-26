ALTER TABLE artist
    ADD COLUMN email varchar(254),
    ADD COLUMN birth_place varchar(255),
    ADD COLUMN death_date date,
    ADD COLUMN death_place varchar(255),
    ADD COLUMN main_residence varchar(255),
    ADD COLUMN nationality varchar(255),
    ADD COLUMN occupation varchar(255),
    ADD COLUMN art_movement varchar(255),
    ADD COLUMN art_style varchar(2000),
    ADD COLUMN preferred_subjects varchar(2000),
    ADD COLUMN painting_techniques varchar(2000),
    ADD COLUMN active_period varchar(255),
    ADD COLUMN contact_public boolean NOT NULL DEFAULT false;
