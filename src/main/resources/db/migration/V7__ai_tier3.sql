-- KI-Erweiterungen, Stufe 3 (Abschnitt 9)

-- Lesesignale für „Wichtig für dich“ (FA-K.9); verlassen den Rechner nie. Je Artikel und Art ein Eintrag.
create table reading_signal (
    article_id  bigint                   not null,
    signal_type varchar(20)              not null,
    created_at  timestamp with time zone not null,
    primary key (article_id, signal_type),
    constraint fk_reading_signal_article foreign key (article_id) references article (id) on delete cascade
);

-- Das zuletzt trainierte Modell (logistische Regression auf Embedding und Abo), genau eine Zeile
create table ranking_model (
    id         integer                  not null primary key,
    model      varchar(200)             not null,
    dimensions integer                  not null,
    weights    varbinary(16384)         not null,
    feed_bias  clob                     not null,
    bias       double precision         not null,
    positives  integer                  not null,
    negatives  integer                  not null,
    trained_at timestamp with time zone not null
);

-- Wahrscheinlichkeit, dass ein Artikel interessiert; Sortierung „Wichtig für dich“
alter table article add column rank_score double precision;
