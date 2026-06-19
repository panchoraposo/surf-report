alter table spots
  add column if not exists good_min_height_m double precision;

alter table spots
  add column if not exists epic_min_height_m double precision;

alter table spots
  add column if not exists good_min_period_s double precision;

alter table spots
  add column if not exists epic_min_period_s double precision;

alter table spots
  add column if not exists epic_max_wind_kmh double precision;

alter table spots
  add column if not exists epic_max_rain_mmh double precision;

