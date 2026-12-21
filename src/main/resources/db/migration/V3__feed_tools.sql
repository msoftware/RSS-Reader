-- Werkzeuge für Feeds (Abschnitt 10.5 bis 10.7)

alter table feed add column source_type varchar(5) not null default 'FEED';
alter table feed add column scraper_config varchar(4000);
alter table feed add column full_text boolean not null default false;
alter table feed add column content_selector varchar(500);
alter table feed add column remove_selectors varchar(2000);
alter table feed add column rewrite_rules varchar(8000);
alter table feed add column fetch_interval_minutes integer;
alter table feed add column user_agent varchar(500);
alter table feed add column paused boolean not null default false;

-- Unveränderter Feed-Inhalt und -Titel, falls Einstellungen des Abos sie verändert haben (sonst null)
alter table article add column feed_content clob;
alter table article add column original_title varchar(1000);
-- Zwischenspeicher für „Volltext laden“
alter table article add column full_text clob;
alter table article add column reading_time_minutes integer;
-- null = kein Video, 0 = Video mit unbekannter Dauer
alter table article add column video_duration_seconds integer;
