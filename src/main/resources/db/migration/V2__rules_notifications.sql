-- Regeln und Benachrichtigungen (Abschnitt 10.2 und 10.3)

create sequence rule_seq start with 1 increment by 50;
create sequence rule_condition_seq start with 1 increment by 50;
create sequence rule_action_seq start with 1 increment by 50;
create sequence notification_log_seq start with 1 increment by 50;

create table rule (
    id              bigint       not null primary key,
    name            varchar(100) not null,
    enabled         boolean      not null default true,
    position        integer      not null default 0,
    scope_type      varchar(10)  not null,
    scope_id        bigint,
    match_mode      varchar(5)   not null,
    stop_processing boolean      not null default false
);

create table rule_condition (
    id          bigint       not null primary key,
    rule_id     bigint       not null,
    position    integer      not null default 0,
    field       varchar(20)  not null,
    operator    varchar(20)  not null,
    match_value varchar(500) not null,
    constraint fk_rule_condition_rule foreign key (rule_id) references rule (id) on delete cascade
);

create table rule_action (
    id             bigint      not null primary key,
    rule_id        bigint      not null,
    position       integer     not null default 0,
    type           varchar(10) not null,
    save_folder_id bigint,
    priority       integer,
    constraint fk_rule_action_rule foreign key (rule_id) references rule (id) on delete cascade,
    constraint fk_rule_action_save_folder foreign key (save_folder_id) references save_folder (id) on delete cascade
);

create index ix_rule_condition_rule on rule_condition (rule_id);
create index ix_rule_action_rule on rule_action (rule_id);

create table notification_log (
    id         bigint                   not null primary key,
    rule_id    bigint,
    article_id bigint,
    created_at timestamp with time zone not null,
    status     varchar(12)              not null,
    priority   integer                  not null default 3,
    error      varchar(500),
    constraint fk_notification_rule foreign key (rule_id) references rule (id) on delete set null,
    constraint fk_notification_article foreign key (article_id) references article (id) on delete set null
);

create index ix_notification_status on notification_log (status, rule_id, created_at);

alter table article add column hidden boolean not null default false;
alter table article add column hidden_by_rule_id bigint;
alter table article add column categories varchar(1000);
alter table article add constraint fk_article_hidden_rule foreign key (hidden_by_rule_id) references rule (id) on delete set null;
