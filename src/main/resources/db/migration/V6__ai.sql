-- KI-Erweiterungen (Abschnitt 9). Die Einstellungen liegen in "setting" unter dem Präfix "ai.".

create sequence ai_result_seq start with 1 increment by 50;
create sequence article_cluster_seq start with 1 increment by 50;

-- Verbrauch je Tag: Tageslimit und Anzeige
create table ai_usage (
    usage_day          date    not null primary key,
    chat_requests      integer not null default 0,
    embedding_requests integer not null default 0,
    tokens_in          bigint  not null default 0,
    tokens_out         bigint  not null default 0
);

-- Vektor je Artikel (FA-K.2), Quelle für den Vektorindex
create table article_embedding (
    article_id   bigint                   not null primary key,
    -- Kopien aus dem Artikel als Filter für die Vektorsuche (Dubletten: andere Abos, 48 Stunden)
    feed_id      bigint,
    published_at timestamp with time zone not null,
    model      varchar(200)             not null,
    dimensions integer                  not null,
    vector     varbinary(16384)         not null,
    created_at timestamp with time zone not null,
    constraint fk_embedding_article foreign key (article_id) references article (id) on delete cascade
);

-- Zwischenspeicher für Chat-Ergebnisse: dieselbe Anfrage kostet nur einmal
create index ix_embedding_model on article_embedding (model, dimensions);

create table ai_result (
    id         bigint                   not null primary key,
    article_id bigint,
    kind       varchar(20)              not null,
    model      varchar(200)             not null,
    input_hash char(64)                 not null,
    content    clob                     not null,
    tokens_in  integer,
    tokens_out integer,
    created_at timestamp with time zone not null,
    constraint fk_ai_result_article foreign key (article_id) references article (id) on delete cascade
);
create index ix_ai_result_lookup on ai_result (kind, input_hash);
create index ix_ai_result_article on ai_result (article_id);

-- Dubletten aus verschiedenen Abos (FA-K.4)
create table article_cluster (
    id              bigint                   not null primary key,
    lead_article_id bigint                   not null,
    created_at      timestamp with time zone not null,
    constraint fk_cluster_lead foreign key (lead_article_id) references article (id) on delete cascade
);
alter table article add column cluster_id bigint;
alter table article add constraint fk_article_cluster foreign key (cluster_id) references article_cluster (id) on delete set null;
create index ix_article_cluster on article (cluster_id);
