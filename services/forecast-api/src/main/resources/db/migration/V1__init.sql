create table if not exists spots (
  id text primary key,
  name text not null,
  lat double precision not null,
  lon double precision not null,
  preferred_swell_dir_deg_min integer,
  preferred_swell_dir_deg_max integer,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists model_runs (
  id bigserial primary key,
  source text not null,
  generated_at timestamptz not null,
  start_time timestamptz not null,
  end_time timestamptz not null,
  unique (source, generated_at)
);

create table if not exists forecast_points (
  id bigserial primary key,
  spot_id text not null references spots(id) on delete cascade,
  model_run_id bigint not null references model_runs(id) on delete cascade,
  valid_time timestamptz not null,
  thgt double precision,
  tper double precision,
  tdir double precision,
  shgt double precision,
  sper double precision,
  sdir double precision,
  whgt double precision,
  wper double precision,
  wdir double precision,
  unique (spot_id, model_run_id, valid_time)
);

create index if not exists idx_forecast_points_spot_time on forecast_points(spot_id, valid_time);
create index if not exists idx_forecast_points_run on forecast_points(model_run_id);

create table if not exists spot_scores (
  id bigserial primary key,
  spot_id text not null references spots(id) on delete cascade,
  valid_time timestamptz not null,
  score_0_100 integer not null,
  reasons_json jsonb not null,
  updated_at timestamptz not null default now(),
  unique (spot_id, valid_time)
);

create index if not exists idx_spot_scores_spot_time on spot_scores(spot_id, valid_time);

