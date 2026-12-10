-- 1) Comunicaciones de novedades de infraestructura por correo (TipoReferenciaFalla.INFRAESTRUCTURA)
ALTER TABLE comunicaciones_falla DROP CONSTRAINT comunicaciones_falla_referencia_tipo_check;
ALTER TABLE comunicaciones_falla ADD CONSTRAINT comunicaciones_falla_referencia_tipo_check
    CHECK (referencia_tipo IN ('OPERACION', 'SUSPENSION', 'MANTENIMIENTO', 'INFRAESTRUCTURA'));

ALTER TABLE comunicaciones_falla_aud DROP CONSTRAINT comunicaciones_falla_aud_referencia_tipo_check;
ALTER TABLE comunicaciones_falla_aud ADD CONSTRAINT comunicaciones_falla_aud_referencia_tipo_check
    CHECK (referencia_tipo IN ('OPERACION', 'SUSPENSION', 'MANTENIMIENTO', 'INFRAESTRUCTURA'));

-- 2) Estado en que queda el componente al cerrar un registro (nulo en registros anteriores)
ALTER TABLE registros_infraestructura ADD COLUMN estado_al_cierre character varying(30)
    CONSTRAINT registros_infraestructura_estado_al_cierre_check
    CHECK (estado_al_cierre IN ('OPERATIVO', 'OPERATIVO_CON_RESTRICCIONES', 'FUERA_DE_SERVICIO'));
ALTER TABLE registros_infraestructura_aud ADD COLUMN estado_al_cierre character varying(30)
    CONSTRAINT registros_infraestructura_aud_estado_al_cierre_check
    CHECK (estado_al_cierre IN ('OPERATIVO', 'OPERATIVO_CON_RESTRICCIONES', 'FUERA_DE_SERVICIO'));

-- 3) Desembarques: pasajeros que bajan en una parada intermedia (bitácora del viaje)
CREATE TABLE desembarques (
    id                uuid                        NOT NULL,
    version           bigint                      NOT NULL,
    creado_en         timestamp(6) with time zone NOT NULL,
    actualizado_en    timestamp(6) with time zone NOT NULL,
    creado_por        uuid,
    modificado_por    uuid,
    operacion_id      uuid                        NOT NULL,
    embarcadero       character varying(30)       NOT NULL,
    cantidad          integer                     NOT NULL,
    fecha_hora        timestamp(6) with time zone NOT NULL,
    registrado_por_id uuid                        NOT NULL,
    CONSTRAINT desembarques_pkey PRIMARY KEY (id),
    CONSTRAINT desembarques_cantidad_check CHECK (cantidad > 0),
    CONSTRAINT desembarques_embarcadero_check
        CHECK (embarcadero IN ('RANCHO_GRANDE', 'CENTRO_CALLE_22', 'CENTRO_VERDE')),
    CONSTRAINT desembarques_operacion_fk FOREIGN KEY (operacion_id) REFERENCES operaciones (id),
    CONSTRAINT desembarques_registrado_por_fk FOREIGN KEY (registrado_por_id) REFERENCES personal (id)
);

CREATE INDEX desembarques_operacion_idx ON desembarques (operacion_id);

CREATE TABLE desembarques_aud (
    id                uuid     NOT NULL,
    rev               bigint   NOT NULL,
    revtype           smallint,
    operacion_id      uuid,
    embarcadero       character varying(30),
    cantidad          integer,
    fecha_hora        timestamp(6) with time zone,
    registrado_por_id uuid,
    CONSTRAINT desembarques_aud_pkey PRIMARY KEY (rev, id),
    CONSTRAINT desembarques_aud_embarcadero_check
        CHECK (embarcadero IN ('RANCHO_GRANDE', 'CENTRO_CALLE_22', 'CENTRO_VERDE')),
    CONSTRAINT desembarques_aud_rev_fk FOREIGN KEY (rev) REFERENCES revisiones (id)
);
