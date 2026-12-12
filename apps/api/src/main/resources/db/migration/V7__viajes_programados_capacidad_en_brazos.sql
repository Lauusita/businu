-- 1) Viajes programados: estado PROGRAMADO. Mientras el viaje no zarpa solo tiene embarcación, recorrido
--    y hora; las condiciones antes de zarpar y la verificación previa se registran al iniciar el zarpe.
ALTER TABLE operaciones DROP CONSTRAINT operaciones_estado_check;
ALTER TABLE operaciones ADD CONSTRAINT operaciones_estado_check
    CHECK (estado IN ('PROGRAMADO', 'EN_CURSO', 'FINALIZADA', 'SUSPENDIDA'));
ALTER TABLE operaciones_aud DROP CONSTRAINT operaciones_aud_estado_check;
ALTER TABLE operaciones_aud ADD CONSTRAINT operaciones_aud_estado_check
    CHECK (estado IN ('PROGRAMADO', 'EN_CURSO', 'FINALIZADA', 'SUSPENDIDA'));

ALTER TABLE operaciones
    ALTER COLUMN estado_nave DROP NOT NULL,
    ALTER COLUMN condicion_climatica DROP NOT NULL,
    ALTER COLUMN nivel_rio DROP NOT NULL,
    ALTER COLUMN verif_aceite_motor DROP NOT NULL,
    ALTER COLUMN verif_bomba_achique DROP NOT NULL,
    ALTER COLUMN verif_chalecos_salvavidas DROP NOT NULL,
    ALTER COLUMN verif_combustible DROP NOT NULL,
    ALTER COLUMN verif_luces_navegacion DROP NOT NULL,
    ALTER COLUMN verif_radio_comunicacion DROP NOT NULL,
    ALTER COLUMN verif_sistema_direccion DROP NOT NULL;

-- Un viaje en curso, finalizado o suspendido siempre tiene sus datos de zarpe
ALTER TABLE operaciones ADD CONSTRAINT operaciones_datos_zarpe_check CHECK (
    estado = 'PROGRAMADO' OR (estado_nave IS NOT NULL AND condicion_climatica IS NOT NULL AND nivel_rio IS NOT NULL
        AND verif_aceite_motor IS NOT NULL AND verif_bomba_achique IS NOT NULL AND verif_chalecos_salvavidas IS NOT NULL
        AND verif_combustible IS NOT NULL AND verif_luces_navegacion IS NOT NULL
        AND verif_radio_comunicacion IS NOT NULL AND verif_sistema_direccion IS NOT NULL));

-- Hora agendada (null si el zarpe se registró directamente, sin programarlo)
ALTER TABLE operaciones ADD COLUMN fecha_hora_programada timestamp(6) with time zone;
ALTER TABLE operaciones_aud ADD COLUMN fecha_hora_programada timestamp(6) with time zone;

CREATE INDEX ix_operaciones_estado ON operaciones (estado);

-- 2) Capacidad máxima de pasajeros: 36 puestos por embarcación
UPDATE embarcacion SET capacidad_pasajeros = 36 WHERE capacidad_pasajeros <> 36;
ALTER TABLE embarcacion ADD CONSTRAINT embarcacion_capacidad_pasajeros_check
    CHECK (capacidad_pasajeros BETWEEN 1 AND 36);

-- 3) Niños de meses hasta 2 años cargados en brazos: son usuarios transportados (cuentan en el total, el
--    sexo, el grupo etario y el destino) pero no ocupan puesto, así que no cuentan para la capacidad.
ALTER TABLE usuarios ADD COLUMN en_brazos integer NOT NULL DEFAULT 0
    CONSTRAINT usuarios_en_brazos_check CHECK (en_brazos >= 0 AND en_brazos <= usuarios_transportados);
ALTER TABLE usuarios_aud ADD COLUMN en_brazos integer;

ALTER TABLE desembarques ADD COLUMN en_brazos integer NOT NULL DEFAULT 0
    CONSTRAINT desembarques_en_brazos_check CHECK (en_brazos >= 0 AND en_brazos <= cantidad);
ALTER TABLE desembarques_aud ADD COLUMN en_brazos integer;
