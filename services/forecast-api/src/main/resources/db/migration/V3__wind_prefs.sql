alter table spots
  add column if not exists preferred_wind_from_deg_min integer;

alter table spots
  add column if not exists preferred_wind_from_deg_max integer;

alter table spots
  add column if not exists wind_notes text;

