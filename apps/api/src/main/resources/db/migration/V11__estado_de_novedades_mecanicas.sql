-- Seguimiento de las novedades mecánicas reportadas en los viajes: cada una queda ABIERTA hasta que
-- un mantenimiento de la misma embarcación la resuelve (fecha de la intervención y referencia).

ALTER TABLE operacion_condiciones_mecanicas
    ADD COLUMN id uuid,
    ADD COLUMN estado character varying(10) NOT NULL DEFAULT 'ABIERTA',
    ADD COLUMN fecha_resolucion timestamp(6) with time zone,
    ADD COLUMN mantenimiento_id uuid;

-- Las novedades ya registradas reciben su id y quedan abiertas.
UPDATE operacion_condiciones_mecanicas SET id = gen_random_uuid() WHERE id IS NULL;

ALTER TABLE operacion_condiciones_mecanicas
    ALTER COLUMN id SET NOT NULL,
    ALTER COLUMN estado DROP DEFAULT,
    ADD CONSTRAINT operacion_condiciones_mecanicas_pkey PRIMARY KEY (id),
    ADD CONSTRAINT operacion_condiciones_mecanicas_estado_check
        CHECK (((estado)::text = ANY ((ARRAY['ABIERTA'::character varying, 'RESUELTA'::character varying])::text[]))),
    ADD CONSTRAINT operacion_condiciones_mecanicas_resolucion_check
        CHECK ((estado = 'ABIERTA' AND mantenimiento_id IS NULL AND fecha_resolucion IS NULL)
            OR (estado = 'RESUELTA' AND mantenimiento_id IS NOT NULL AND fecha_resolucion IS NOT NULL)),
    ADD CONSTRAINT fk_condicion_mecanica_mantenimiento
        FOREIGN KEY (mantenimiento_id) REFERENCES mantenimientos(id);

CREATE INDEX ix_condiciones_mecanicas_operacion ON operacion_condiciones_mecanicas (operacion_id);
CREATE INDEX ix_condiciones_mecanicas_mantenimiento ON operacion_condiciones_mecanicas (mantenimiento_id);
CREATE INDEX ix_condiciones_mecanicas_abiertas ON operacion_condiciones_mecanicas (estado) WHERE estado = 'ABIERTA';
