-- Instalación en un proyecto Supabase NUEVO. No repetir en el proyecto ya configurado.
BEGIN;
CREATE TABLE public.incidents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    author_id UUID NOT NULL REFERENCES auth.users(id),
    title TEXT NOT NULL CHECK (char_length(title) BETWEEN 3 AND 100),
    description TEXT NOT NULL CHECK (char_length(description) BETWEEN 5 AND 1000),
    category TEXT NOT NULL CHECK (category IN ('BACHE','AGUA','BASURA','LUZ','OTRO')),
    latitude DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    status TEXT NOT NULL DEFAULT 'PENDIENTE' CHECK (status IN ('PENDIENTE','REVISION','RESUELTO')),
    photo TEXT NOT NULL CHECK (char_length(photo) > 0),
    votes INTEGER NOT NULL DEFAULT 0 CHECK (votes >= 0),
    created_at BIGINT NOT NULL DEFAULT (extract(epoch FROM now()) * 1000)::BIGINT
);
CREATE TABLE public.votes (
    incident_id UUID NOT NULL REFERENCES public.incidents(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES auth.users(id),
    created_at TIMESTAMPTZ DEFAULT now(),
    PRIMARY KEY (incident_id,user_id)
);
ALTER TABLE public.incidents ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.votes ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.incidents, public.votes FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT ON public.incidents TO authenticated;
GRANT UPDATE (status) ON public.incidents TO authenticated;
GRANT SELECT ON public.votes TO authenticated;
CREATE POLICY "Consultar incidencias" ON public.incidents FOR SELECT TO authenticated USING (true);
CREATE POLICY "Crear incidencias propias" ON public.incidents FOR INSERT TO authenticated
    WITH CHECK (auth.uid() = author_id AND votes = 0 AND status = 'PENDIENTE');
CREATE POLICY "Actualizar estado propio" ON public.incidents FOR UPDATE TO authenticated
    USING (auth.uid() = author_id) WITH CHECK (auth.uid() = author_id);
CREATE POLICY "Consultar votos propios" ON public.votes FOR SELECT TO authenticated USING (auth.uid() = user_id);
CREATE OR REPLACE FUNCTION public.confirm_incident(p_incident_id UUID)
RETURNS BOOLEAN LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
BEGIN
    IF auth.uid() IS NULL THEN RAISE EXCEPTION 'Usuario no autenticado'; END IF;
    INSERT INTO public.votes (incident_id,user_id) VALUES (p_incident_id,auth.uid()) ON CONFLICT DO NOTHING;
    IF NOT FOUND THEN RETURN FALSE; END IF;
    UPDATE public.incidents SET votes = votes + 1 WHERE id = p_incident_id;
    RETURN TRUE;
END;
$$;
REVOKE ALL ON FUNCTION public.confirm_incident(UUID) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.confirm_incident(UUID) TO authenticated;
-- Crear antes el bucket evidence en Storage: privado, 5 MB, image/jpeg.
CREATE POLICY "Consultar fotografias" ON storage.objects FOR SELECT TO authenticated USING (bucket_id = 'evidence');
CREATE POLICY "Subir fotografias propias" ON storage.objects FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'evidence' AND (storage.foldername(name))[1] = auth.uid()::text);
CREATE POLICY "Actualizar fotografias propias" ON storage.objects FOR UPDATE TO authenticated
    USING (bucket_id = 'evidence' AND (storage.foldername(name))[1] = auth.uid()::text)
    WITH CHECK (bucket_id = 'evidence' AND (storage.foldername(name))[1] = auth.uid()::text);
COMMIT;
