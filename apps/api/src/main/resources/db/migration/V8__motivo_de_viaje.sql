-- Motivo de viaje de los usuarios de cada abordaje: estudio, trabajo, turismo o movilidad (solo desplazarse).
-- Es una distribución como el sexo o el grupo etario: en cada abordaje nuevo suma el total de usuarios.
-- Los abordajes registrados antes de esta migración quedan sin motivo.
CREATE TABLE usuarios_motivo_viaje (
    usuario_id   uuid                  NOT NULL,
    motivo_viaje character varying(20) NOT NULL,
    cantidad     integer               NOT NULL,
    CONSTRAINT usuarios_motivo_viaje_pkey PRIMARY KEY (motivo_viaje, usuario_id),
    CONSTRAINT usuarios_motivo_viaje_cantidad_check CHECK (cantidad > 0),
    CONSTRAINT usuarios_motivo_viaje_motivo_check CHECK (motivo_viaje IN ('ESTUDIO', 'TRABAJO', 'TURISMO', 'MOVILIDAD')),
    CONSTRAINT usuarios_motivo_viaje_usuario_fk FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
);

CREATE TABLE usuarios_motivo_viaje_aud (
    rev          bigint                NOT NULL,
    revtype      smallint,
    usuario_id   uuid                  NOT NULL,
    motivo_viaje character varying(20) NOT NULL,
    cantidad     integer               NOT NULL,
    CONSTRAINT usuarios_motivo_viaje_aud_pkey PRIMARY KEY (cantidad, rev, motivo_viaje, usuario_id),
    CONSTRAINT usuarios_motivo_viaje_aud_motivo_check CHECK (motivo_viaje IN ('ESTUDIO', 'TRABAJO', 'TURISMO', 'MOVILIDAD')),
    CONSTRAINT usuarios_motivo_viaje_aud_rev_fk FOREIGN KEY (rev) REFERENCES revisiones (id)
);
