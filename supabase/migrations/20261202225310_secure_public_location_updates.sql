BEGIN;

DROP POLICY IF EXISTS "Anyone can insert location updates" ON public.location_updates;
DROP POLICY IF EXISTS "Anyone can read location updates" ON public.location_updates;
DROP POLICY IF EXISTS "Users can insert own location updates" ON public.location_updates;
DROP POLICY IF EXISTS "Users can view own location updates" ON public.location_updates;

REVOKE ALL PRIVILEGES ON TABLE public.location_updates FROM PUBLIC, anon, authenticated;

COMMIT;
