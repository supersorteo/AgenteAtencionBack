CREATE TABLE config_global (
    clave VARCHAR(100) PRIMARY KEY,
    valor VARCHAR(255) NOT NULL,
    actualizado_en TIMESTAMP DEFAULT NOW()
);

INSERT INTO config_global (clave, valor) VALUES
  ('tasa_uyu_usd', '40'),
  ('tasa_ars_usd', '1500');
