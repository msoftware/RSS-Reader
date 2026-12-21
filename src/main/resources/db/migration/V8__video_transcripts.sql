-- Transkripte und Zusammenfassungen von YouTube-Videos
create table video_transcript
(
    article_id       bigint                   not null primary key,
    video_id         varchar(20)              not null,
    status           varchar(20)              not null,
    language         varchar(20),
    transcript       clob,
    error            varchar(500),
    attempts         integer                  not null,
    fetched_at       timestamp with time zone not null,
    next_attempt_at  timestamp with time zone,
    summary          clob,
    summary_model    varchar(200),
    summarized_at    timestamp with time zone,
    summary_attempts integer                  not null default 0,
    summary_error    varchar(500),
    constraint fk_video_transcript_article foreign key (article_id) references article (id) on delete cascade
);

create index idx_video_transcript_retry on video_transcript (status, next_attempt_at);
