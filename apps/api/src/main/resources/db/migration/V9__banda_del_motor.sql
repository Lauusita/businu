-- Banda (ubicación) de cada motor: babor o estribor. La interfaz identifica los motores por su banda
-- («Motor babor», «Motor estribor») y no por el serial.
ALTER TABLE motor ADD COLUMN banda character varying(10);
ALTER TABLE motor_aud ADD COLUMN banda character varying(10);

-- Corrección del serial del motor de Yapel (faltaba un dígito)
UPDATE motor SET serial = '3B616347' WHERE serial = '3B61347';

-- Ubicación confirmada de los motores del piloto
UPDATE motor SET banda = 'BABOR'    WHERE serial IN ('3B612780', '3B60995');
UPDATE motor SET banda = 'ESTRIBOR' WHERE serial IN ('3B601567', '3B616347');

-- Cualquier otro motor: el primero registrado de cada embarcación queda a babor y el siguiente a estribor
DO $$
DECLARE
    m record;
BEGIN
    FOR m IN SELECT id, embarcacion_id FROM motor WHERE banda IS NULL ORDER BY embarcacion_id, creado_en, serial LOOP
        UPDATE motor SET banda = CASE
                WHEN EXISTS (SELECT 1 FROM motor o WHERE o.embarcacion_id = m.embarcacion_id AND o.banda = 'BABOR')
                THEN 'ESTRIBOR' ELSE 'BABOR' END
        WHERE id = m.id;
    END LOOP;
END $$;

ALTER TABLE motor ALTER COLUMN banda SET NOT NULL;
ALTER TABLE motor ADD CONSTRAINT motor_banda_check CHECK (banda IN ('BABOR', 'ESTRIBOR'));
ALTER TABLE motor ADD CONSTRAINT motor_embarcacion_banda_key UNIQUE (embarcacion_id, banda);
ALTER TABLE motor_aud ADD CONSTRAINT motor_aud_banda_check CHECK (banda IN ('BABOR', 'ESTRIBOR'));
