/* =====================================================================
   COMPLEMENTO PARA LA BASE QUE YA TIENEN EN AIVEN (MySQL 8.4)
   ---------------------------------------------------------------------
   NO BORRA NADA. Sus alumnos (20260001, 20260002, ...) se quedan igual.
   Solo agrega lo que la ventana necesita y todavía no existe:

     1) Columna ESTUDIANTES.FECHA_NACIMIENTO  (paso 1 de "Nuevo alumno")
     2) Tabla ESTUDIANTE_MATERIA              (paso 3: "Materias que cursa")
     3) Si DOMICILIOS tiene NUM_EXTERIOR / NUM_INTERIOR obligatorios, los
        vuelve opcionales (la ventana guarda "calle y número" en CALLE).
     4) Llena fecha y materias de los 4 alumnos de ejemplo (si existen).

   Se puede ejecutar las veces que sea: cada paso revisa primero si ya
   está hecho (consulta information_schema) y si sí, no hace nada.
   No usa procedimientos almacenados: solo SET / PREPARE / EXECUTE.

   CÓMO: en NetBeans > Services > la conexión de Aiven > Execute Command,
   pega TODO este archivo y ejecútalo (o en Workbench / DBeaver).
   ===================================================================== */


/* ---------------------------------------------------------------
   1) ESTUDIANTES.FECHA_NACIMIENTO
      Se agrega permitiendo NULL porque los alumnos que ya existen no
      tienen fecha. La ventana la pide siempre al dar de alta o editar.
   --------------------------------------------------------------- */
SET @existe := (SELECT COUNT(*) FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND UPPER(TABLE_NAME) = 'ESTUDIANTES'
                   AND UPPER(COLUMN_NAME) = 'FECHA_NACIMIENTO');
SET @sql := IF(@existe = 0,
    'ALTER TABLE ESTUDIANTES ADD COLUMN FECHA_NACIMIENTO DATE NULL',
    'SELECT ''1) FECHA_NACIMIENTO ya existia'' AS AVISO');
PREPARE paso FROM @sql;  EXECUTE paso;  DEALLOCATE PREPARE paso;


/* ---------------------------------------------------------------
   2) ESTUDIANTE_MATERIA
      Las columnas se crean del MISMO tipo que ESTUDIANTES.NO_CONTROL y
      CAT_MATERIAS.ID_MATERIA (si no, MySQL no deja crear la llave foránea).
   --------------------------------------------------------------- */
SET @tipoControl := (SELECT COLUMN_TYPE FROM information_schema.COLUMNS
                      WHERE TABLE_SCHEMA = DATABASE()
                        AND UPPER(TABLE_NAME) = 'ESTUDIANTES'
                        AND UPPER(COLUMN_NAME) = 'NO_CONTROL');
SET @tipoMateria := (SELECT COLUMN_TYPE FROM information_schema.COLUMNS
                      WHERE TABLE_SCHEMA = DATABASE()
                        AND UPPER(TABLE_NAME) = 'CAT_MATERIAS'
                        AND UPPER(COLUMN_NAME) = 'ID_MATERIA');
SET @sql := CONCAT(
    'CREATE TABLE IF NOT EXISTS ESTUDIANTE_MATERIA (',
    '  NO_CONTROL ', @tipoControl, ' NOT NULL,',
    '  ID_MATERIA ', @tipoMateria, ' NOT NULL,',
    '  CONSTRAINT PK_ESTUDIANTE_MATERIA PRIMARY KEY (NO_CONTROL, ID_MATERIA),',
    '  CONSTRAINT FK_EM_ESTUDIANTE FOREIGN KEY (NO_CONTROL) REFERENCES ESTUDIANTES (NO_CONTROL),',
    '  CONSTRAINT FK_EM_MATERIA    FOREIGN KEY (ID_MATERIA) REFERENCES CAT_MATERIAS (ID_MATERIA)',
    ') ENGINE = InnoDB DEFAULT CHARSET = utf8mb4');
PREPARE paso FROM @sql;  EXECUTE paso;  DEALLOCATE PREPARE paso;


/* ---------------------------------------------------------------
   3) DOMICILIOS: NUM_EXTERIOR / NUM_INTERIOR opcionales (solo si existen)
   --------------------------------------------------------------- */
SET @existe := (SELECT COUNT(*) FROM information_schema.COLUMNS
                 WHERE TABLE_SCHEMA = DATABASE()
                   AND UPPER(TABLE_NAME) = 'DOMICILIOS'
                   AND UPPER(COLUMN_NAME) = 'NUM_EXTERIOR'
                   AND IS_NULLABLE = 'NO');
SET @sql := IF(@existe = 1,
    'ALTER TABLE DOMICILIOS MODIFY NUM_EXTERIOR VARCHAR(10) NULL',
    'SELECT ''3) DOMICILIOS no necesita cambios'' AS AVISO');
PREPARE paso FROM @sql;  EXECUTE paso;  DEALLOCATE PREPARE paso;


/* ---------------------------------------------------------------
   4) DATOS DE LOS 4 ALUMNOS DE EJEMPLO (solo si existen y les falta)
      Se buscan por correo, igual que en el script del equipo.
   --------------------------------------------------------------- */
UPDATE ESTUDIANTES SET FECHA_NACIMIENTO = '2006-05-12' WHERE CORREO = 'juan.perez@correo.com'     AND FECHA_NACIMIENTO IS NULL;
UPDATE ESTUDIANTES SET FECHA_NACIMIENTO = '2005-09-03' WHERE CORREO = 'maria.garcia@correo.com'   AND FECHA_NACIMIENTO IS NULL;
UPDATE ESTUDIANTES SET FECHA_NACIMIENTO = '2004-02-21' WHERE CORREO = 'carlos.ramirez@correo.com' AND FECHA_NACIMIENTO IS NULL;
UPDATE ESTUDIANTES SET FECHA_NACIMIENTO = '2003-11-08' WHERE CORREO = 'ana.martinez@correo.com'   AND FECHA_NACIMIENTO IS NULL;

-- INSERT IGNORE: si ya tenía esa materia, no marca error ni la repite
INSERT IGNORE INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 1 FROM ESTUDIANTES WHERE CORREO = 'juan.perez@correo.com';
INSERT IGNORE INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 2 FROM ESTUDIANTES WHERE CORREO = 'juan.perez@correo.com';
INSERT IGNORE INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 3 FROM ESTUDIANTES WHERE CORREO = 'maria.garcia@correo.com';
INSERT IGNORE INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 1 FROM ESTUDIANTES WHERE CORREO = 'carlos.ramirez@correo.com';
INSERT IGNORE INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 1 FROM ESTUDIANTES WHERE CORREO = 'ana.martinez@correo.com';
INSERT IGNORE INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 2 FROM ESTUDIANTES WHERE CORREO = 'ana.martinez@correo.com';
INSERT IGNORE INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 3 FROM ESTUDIANTES WHERE CORREO = 'ana.martinez@correo.com';

COMMIT;


/* ---------------------------------------------------------------
   5) VERIFICACIÓN: lo mismo que lee la ventana al abrir.
      Deben salir sus alumnos (sin los dados de baja) con su fecha.
   --------------------------------------------------------------- */
SELECT E.NO_CONTROL, E.NOMBRE, E.APELLIDO_PAT, E.FECHA_NACIMIENTO, C.CARRERA, ES.DETALLES AS ESTATUS
  FROM ESTUDIANTES E
  JOIN CAT_CARRERAS C  ON C.ID_CARRERA  = E.ID_CARRERA
  JOIN CAT_ESTATUS  ES ON ES.ID_ESTATUS = E.ID_ESTATUS
 WHERE E.ID_ESTATUS <> 'BA'
 ORDER BY E.NO_CONTROL;

SELECT * FROM ESTUDIANTE_MATERIA ORDER BY NO_CONTROL, ID_MATERIA;
