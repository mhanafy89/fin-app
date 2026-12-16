-- Slice 1 schema: users, currencies, accounts, categories, double-entry journal,
-- budget assignments and idempotency. See docs/decisions/0002 and 0003.

create table currency (
    code     char(3)  primary key check (code ~ '^[A-Z]{3}$'),
    exponent smallint not null check (exponent between 0 and 4),
    enabled  boolean  not null
);

-- MVP currency set (PRD FR-008). AED is added with the UAE expansion.
insert into currency (code, exponent, enabled) values
    ('EGP', 2, true),
    ('SAR', 2, true),
    ('USD', 2, true);

create table app_user (
    id         uuid        primary key,
    subject    text        not null unique,
    time_zone  text        not null,
    created_at timestamptz not null default now()
);

create table account (
    id          uuid        primary key,
    user_id     uuid        not null references app_user (id),
    name        text        not null check (length(btrim(name)) between 1 and 100),
    type        text        not null check (type in ('CASH', 'BANK', 'WALLET', 'OTHER')),
    kind        text        not null check (kind in ('ASSET', 'LIABILITY')),
    currency    char(3)     not null references currency (code),
    created_at  timestamptz not null default now(),
    archived_at timestamptz,
    unique (id, user_id),
    unique (id, user_id, currency)
);
create index account_user_idx on account (user_id);

create table category (
    id          uuid        primary key,
    user_id     uuid        not null references app_user (id),
    name        text        not null check (length(btrim(name)) between 1 and 100),
    created_at  timestamptz not null default now(),
    archived_at timestamptz,
    unique (id, user_id)
);
create unique index category_user_name_uq on category (user_id, lower(name)) where archived_at is null;

create table txn (
    id             uuid        primary key,
    user_id        uuid        not null references app_user (id),
    type           text        not null check (type in ('OPENING_BALANCE', 'INCOME', 'EXPENSE')),
    status         text        not null default 'POSTED' check (status in ('POSTED')),
    effective_date date        not null,
    payee          text        check (payee is null or length(payee) <= 200),
    memo           text        check (memo is null or length(memo) <= 1000),
    source_channel text        not null default 'API',
    version        integer     not null default 1,
    created_at     timestamptz not null default now(),
    updated_at     timestamptz not null default now(),
    unique (id, user_id)
);
create index txn_user_date_idx on txn (user_id, effective_date);

-- Signed amounts: positive = debit, negative = credit.
create table journal_line (
    id             bigint generated always as identity primary key,
    txn_id         uuid     not null,
    user_id        uuid     not null,
    line_no        smallint not null,
    account_id     uuid,
    system_account text     check (system_account in ('OPENING_BALANCE_EQUITY', 'INCOME', 'EXPENSE')),
    category_id    uuid,
    currency       char(3)  not null references currency (code),
    amount_minor   bigint   not null check (amount_minor <> 0),
    unique (txn_id, line_no),
    foreign key (txn_id, user_id) references txn (id, user_id),
    -- Ties every account line to an account of the same user and currency.
    foreign key (account_id, user_id, currency) references account (id, user_id, currency),
    foreign key (category_id, user_id) references category (id, user_id),
    check ((account_id is null) <> (system_account is null)),
    check (category_id is null or system_account = 'EXPENSE')
);
create index journal_line_account_idx on journal_line (account_id);
create index journal_line_user_currency_idx on journal_line (user_id, currency);

-- Every transaction's lines must sum to zero per currency, with at least two lines.
create function assert_txn_balanced(p_txn_id uuid) returns void
    language plpgsql as
$$
begin
    if (select count(*) from journal_line where txn_id = p_txn_id) < 2 then
        raise exception 'transaction % must have at least two journal lines', p_txn_id
            using errcode = '23514';
    end if;
    if exists (select 1
               from journal_line
               where txn_id = p_txn_id
               group by currency
               having sum(amount_minor) <> 0) then
        raise exception 'journal lines of transaction % do not balance', p_txn_id
            using errcode = '23514';
    end if;
end;
$$;

create function journal_line_balanced_trg() returns trigger
    language plpgsql as
$$
begin
    perform assert_txn_balanced(new.txn_id);
    return null;
end;
$$;

create constraint trigger journal_line_balanced
    after insert on journal_line
    deferrable initially deferred
    for each row execute function journal_line_balanced_trg();

create function txn_balanced_trg() returns trigger
    language plpgsql as
$$
begin
    perform assert_txn_balanced(new.id);
    return null;
end;
$$;

create constraint trigger txn_balanced
    after insert on txn
    deferrable initially deferred
    for each row execute function txn_balanced_trg();

-- The journal is append-only (PRD §7.1). Corrections arrive as new entries in Phase 1.
create function journal_line_immutable_trg() returns trigger
    language plpgsql as
$$
begin
    raise exception 'journal_line is append-only' using errcode = '55000';
end;
$$;

create trigger journal_line_immutable
    before update or delete on journal_line
    for each row execute function journal_line_immutable_trg();

-- Assignment changes are recorded as deltas; "assigned" is their sum.
create table budget_assignment (
    id           bigint generated always as identity primary key,
    user_id      uuid        not null,
    category_id  uuid        not null,
    period_start date        not null,
    period_end   date        not null,
    currency     char(3)     not null references currency (code),
    delta_minor  bigint      not null check (delta_minor <> 0),
    created_at   timestamptz not null default now(),
    foreign key (category_id, user_id) references category (id, user_id),
    check (period_end >= period_start)
);
create index budget_assignment_user_idx on budget_assignment (user_id, currency, period_start);

create table idempotency_record (
    user_id      uuid        not null references app_user (id),
    scope        text        not null,
    key          text        not null check (length(key) between 8 and 128),
    request_hash text        not null,
    resource_id  uuid        not null,
    created_at   timestamptz not null default now(),
    primary key (user_id, scope, key)
);
