---
inclusion: fileMatch
fileMatchPattern: "**/*.sql"
---
# Base de datos

- `schema.sql` es la única fuente del esquema; debe poder ejecutarse muchas veces: `CREATE TABLE IF NOT EXISTS`, `ALTER TABLE ... ADD COLUMN IF NOT EXISTS`, y para restricciones `DROP CONSTRAINT IF EXISTS` seguido de `ADD CONSTRAINT`. Ver el final del archivo como modelo.
- Las enumeraciones son `VARCHAR` con `CHECK`; si se agrega un valor al enum de Java, se actualiza el `CHECK` correspondiente (ejemplo: `ck_pqrs_estado`, `ck_pqrs_canal`).
- `data.sql`: datos de prueba con ids entre 1 y 999 usando `MERGE INTO ... KEY (id)`. Se ejecuta en cada arranque; lo que se edite desde la aplicación en esas filas no debe perderse.
- Tablas y columnas en `snake_case`, singular, sin tildes. Una restricción nueva lleva nombre (`ck_`, `fk_`, `uq_`).
- Probar siempre con una base vacía y con una base ya existente.
