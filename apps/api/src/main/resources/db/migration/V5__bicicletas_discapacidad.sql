-- Acceso por la entrada trasera: usuarios que suben con bicicleta (usan el apoya bicicletas)
-- y usuarios con discapacidad, por tipo. Ambos son subconjuntos del total del abordaje.
ALTER TABLE usuarios ADD COLUMN con_bicicleta integer NOT NULL DEFAULT 0
    CONSTRAINT usuarios_con_bicicleta_check CHECK (con_bicicleta >= 0);
ALTER TABLE usuarios_aud ADD COLUMN con_bicicleta integer;

CREATE TABLE usuarios_discapacidad (
    usuario_id        uuid                  NOT NULL,
    tipo_discapacidad character varying(30) NOT NULL,
    cantidad          integer               NOT NULL,
    CONSTRAINT usuarios_discapacidad_pkey PRIMARY KEY (tipo_discapacidad, usuario_id),
    CONSTRAINT usuarios_discapacidad_cantidad_check CHECK (cantidad > 0),
    CONSTRAINT usuarios_discapacidad_tipo_check CHECK (tipo_discapacidad IN
        ('SILLA_DE_RUEDAS', 'MOVILIDAD_REDUCIDA', 'VISUAL', 'AUDITIVA', 'INTELECTUAL_PSICOSOCIAL', 'OTRA')),
    CONSTRAINT usuarios_discapacidad_usuario_fk FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
);

CREATE TABLE usuarios_discapacidad_aud (
    rev               bigint                NOT NULL,
    revtype           smallint,
    usuario_id        uuid                  NOT NULL,
    tipo_discapacidad character varying(30) NOT NULL,
    cantidad          integer               NOT NULL,
    CONSTRAINT usuarios_discapacidad_aud_pkey PRIMARY KEY (cantidad, rev, tipo_discapacidad, usuario_id),
    CONSTRAINT usuarios_discapacidad_aud_tipo_check CHECK (tipo_discapacidad IN
        ('SILLA_DE_RUEDAS', 'MOVILIDAD_REDUCIDA', 'VISUAL', 'AUDITIVA', 'INTELECTUAL_PSICOSOCIAL', 'OTRA')),
    CONSTRAINT usuarios_discapacidad_aud_rev_fk FOREIGN KEY (rev) REFERENCES revisiones (id)
);
