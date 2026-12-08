-- Apoya bicicletas: unos 8 puestos por embarcación (ajustable por embarcación)
ALTER TABLE embarcacion ADD COLUMN capacidad_bicicletas integer NOT NULL DEFAULT 8
    CONSTRAINT embarcacion_capacidad_bicicletas_check CHECK (capacidad_bicicletas >= 0);
ALTER TABLE embarcacion_aud ADD COLUMN capacidad_bicicletas integer;

-- Bicicletas que bajan con los pasajeros en una parada intermedia (liberan puestos)
ALTER TABLE desembarques ADD COLUMN con_bicicleta integer NOT NULL DEFAULT 0
    CONSTRAINT desembarques_con_bicicleta_check CHECK (con_bicicleta >= 0 AND con_bicicleta <= cantidad);
ALTER TABLE desembarques_aud ADD COLUMN con_bicicleta integer;
