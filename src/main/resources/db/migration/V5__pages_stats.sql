-- Gespeicherte Webseiten (Abschnitt 10.4) und Feed-Statistiken (Abschnitt 10.8)

-- FEED = aus einem Abo, PAGE = über „Seite speichern“ angelegt
alter table article add column origin varchar(4) not null default 'FEED';
-- Seite ließ sich beim Speichern nicht laden (FA-E.4.4)
alter table article add column fetch_failed boolean not null default false;
-- Zuerst aufgeklappt oder im Original geöffnet (FA-E.8.1, Spalte „Geöffnet“)
alter table article add column opened_at timestamp with time zone;
create index ix_article_origin on article (origin, fetched_at);

-- Seit wann ein Abo fehlerhaft ist (Status in der Statistik)
alter table feed add column error_since timestamp with time zone;
update feed set error_since = coalesce(last_success_at, created_at) where error_count > 0;

-- Zähler je Abo und Tag, damit die Statistik die Aufbewahrungs-Löschung übersteht (FA-E.8.3)
create table feed_daily_stat (
    feed_id         bigint  not null,
    stat_day        date    not null,
    new_articles    integer not null default 0,
    opened_articles integer not null default 0,
    primary key (feed_id, stat_day),
    constraint fk_feed_daily_stat_feed foreign key (feed_id) references feed (id) on delete cascade
);

-- Startwerte aus den vorhandenen Artikeln, gezählt am Tag der Veröffentlichung
insert into feed_daily_stat (feed_id, stat_day, new_articles, opened_articles)
select feed_id, least(cast(published_at as date), current_date), count(*), 0
from article
where feed_id is not null
group by feed_id, least(cast(published_at as date), current_date);
