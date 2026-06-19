alter table spots
  add column if not exists good_min_power_kwm double precision;

alter table spots
  add column if not exists epic_min_power_kwm double precision;

