-- Horómetro que tenía cada motor antes de registrar el zarpe del viaje. Permite corregir una lectura
-- inicial mal digitada (o anular el viaje) devolviendo el horómetro del motor a su valor anterior.
-- Los viajes existentes quedan en NULL: se usa la última lectura final del motor en otro viaje.
ALTER TABLE operacion_horometros ADD COLUMN horometro_previo numeric(10,1);
