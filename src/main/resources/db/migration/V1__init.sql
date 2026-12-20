-- Grundschema des RSS Readers (Abschnitt 3 des Anforderungsdokuments)

create sequence feed_folder_seq start with 1 increment by 50;
create sequence feed_seq start with 1 increment by 50;
create sequence article_seq start with 1 increment by 50;
create sequence save_folder_seq start with 1 increment by 50;

create table feed_folder (
    id       bigint       not null primary key,
    name     varchar(100) not null,
    position integer      not null default 0,
    constraint uk_feed_folder_name unique (name)
);

create table feed (
    id              bigint                   not null primary key,
    feed_url        varchar(2048)            not null,
    site_url        varchar(2048),
    title           varchar(500),
    custom_title    varchar(500),
    description     varchar(2000),
    favicon_url     varchar(2048),
    folder_id       bigint,
    position        integer                  not null default 0,
    etag            varchar(500),
    last_modified   varchar(100),
    last_fetched_at timestamp with time zone,
    last_success_at timestamp with time zone,
    last_error      varchar(2000),
    error_count     integer                  not null default 0,
    created_at      timestamp with time zone not null,
    constraint uk_feed_url unique (feed_url),
    constraint fk_feed_folder foreign key (folder_id) references feed_folder (id) on delete set null
);

create table article (
    id                  bigint                   not null primary key,
    feed_id             bigint,
    feed_title_snapshot varchar(500),
    guid                varchar(2048)            not null,
    guid_hash           char(64)                 not null,
    link                varchar(2048),
    title               varchar(1000),
    author              varchar(500),
    summary             varchar(600),
    content             clob,
    image_url           varchar(2048),
    published_at        timestamp with time zone not null,
    fetched_at          timestamp with time zone not null,
    read                boolean                  not null default false,
    read_at             timestamp with time zone,
    starred             boolean                  not null default false,
    starred_at          timestamp with time zone,
    constraint uk_article_feed_guid unique (feed_id, guid_hash),
    constraint fk_article_feed foreign key (feed_id) references feed (id) on delete set null
);

create index ix_article_feed_published on article (feed_id, published_at);
create index ix_article_published on article (published_at, id);
create index ix_article_read on article (read);
create index ix_article_starred on article (starred);
create index ix_article_fetched on article (fetched_at);

create table save_folder (
    id         bigint                   not null primary key,
    name       varchar(100)             not null,
    position   integer                  not null default 0,
    created_at timestamp with time zone not null,
    constraint uk_save_folder_name unique (name)
);

create table saved_article (
    save_folder_id bigint                   not null,
    article_id     bigint                   not null,
    saved_at       timestamp with time zone not null,
    primary key (save_folder_id, article_id),
    constraint fk_saved_folder foreign key (save_folder_id) references save_folder (id) on delete cascade,
    constraint fk_saved_article foreign key (article_id) references article (id) on delete cascade
);

create index ix_saved_article_folder on saved_article (save_folder_id);
create index ix_saved_article_article on saved_article (article_id);

create table setting (
    setting_key   varchar(100)  not null primary key,
    setting_value varchar(4000)
);
