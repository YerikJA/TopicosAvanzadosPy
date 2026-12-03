/* =====================================================================
   SCRIPT DEL EQUIPO AZUL (Script_U3_Azul_OK_1) PASADO A MySQL 8.4 (Aiven)
   + LO QUE PIDE LA INTERFAZ
   ---------------------------------------------------------------------
   Mismas tablas, columnas, llaves y reglas que el original. Lo agregado
   va marcado con  -- NUEVO  y lo que cambió por ser MySQL con  -- MySQL.

   CÓMO EJECUTARLO
   - Conéctate a Aiven (NetBeans > Services, MySQL Workbench o DBeaver) con
     el usuario avnadmin y la base defaultdb (la de config.properties).
   - Ejecuta TODO el script. Se puede repetir: primero BORRA lo que haya.
   - ¿Ya tienes tus tablas y alumnos cargados y NO quieres borrarlos?
     Usa mejor sql/Complemento_BD_existente.sql: solo agrega lo que falta.

   DIFERENCIAS CON LA VERSIÓN DE ORACLE                          -- MySQL
   - No hay CONN / CREATE USER: en Aiven se usa avnadmin y defaultdb.
   - VARCHAR2 -> VARCHAR,  NUMBER -> INT / DECIMAL(4,2) / TINYINT.
   - NO_CONTROL: GENERATED ... AS IDENTITY -> AUTO_INCREMENT (empieza en
     20260001). MySQL no deja poner CHECK sobre una columna AUTO_INCREMENT,
     por eso CK_EST_NOCONTROL ya no existe (el AUTO_INCREMENT siempre da
     números de 8 dígitos).
   - Las llaves foráneas van al final de cada tabla: MySQL 8.4 IGNORA el
     "REFERENCES" escrito junto a la columna (no marcaría error, pero
     tampoco revisaría nada).
   - MySQL compara textos SIN distinguir mayúsculas ('a' = 'A'), así que
     los CHECK de "todo en mayúsculas/minúsculas" usan COLLATE utf8mb4_bin.
   - En la vista, || (concatenar en Oracle) es CONCAT_WS en MySQL.

   COMPARACIÓN CON script_base_acomodado (BD_CRUD_equipo):
   +--------------------+--------------------------+---------------------------+
   | Tema               | script_base_acomodado    | Script_U3_Azul_OK_1 (base)|
   +--------------------+--------------------------+---------------------------+
   | NO_CONTROL         | texto, lo escribe        | número, lo genera la BD   |
   |                    | el usuario               | (20260001, 20260002...)   |
   | Sexo / Semestre    | opcionales               | obligatorios (NOT NULL)   |
   | Domicilio          | calle, num ext, num int, | calle (con número) + CP   |
   |                    | CP                       |                           |
   | Fecha nacimiento   | sí                       | NO  -> se agrega (NUEVO)  |
   | Materias por alumno| ESTUDIANTE_MATERIA       | NO  -> se agrega (NUEVO)  |
   +--------------------+--------------------------+---------------------------+
   La ventana "Nuevo alumno" captura la FECHA DE NACIMIENTO (paso 1) y las
   MATERIAS QUE CURSA (paso 3); sin columna ni tabla no habría dónde
   guardarlas.

   NO hay procedimientos almacenados: todo el CRUD se hace desde Java con
   SELECT / INSERT / UPDATE normales (AlumnoDAO).
   ===================================================================== */


/* =====================================================
   1.B) DROP (vistas primero, luego tablas: de hijas a padres)
   ===================================================== */
DROP VIEW  IF EXISTS V_RPT_ESTUDIANTES;
DROP VIEW  IF EXISTS V_RPT_MATERIAS;

DROP TABLE IF EXISTS ESTUDIANTE_MATERIA;   -- NUEVO
DROP TABLE IF EXISTS DOMICILIOS;
DROP TABLE IF EXISTS ESTUDIANTES;
DROP TABLE IF EXISTS CAT_MATERIAS;
DROP TABLE IF EXISTS CAT_CARRERAS;
DROP TABLE IF EXISTS CAT_SEXOS;
DROP TABLE IF EXISTS CAT_ESTATUS;


/* =====================================================
   1.C) CREATE TABLES
   - Prefijo CAT_ = tabla de catalogo.
   - En catalogos: UNIQUE + CHECK (todo en MAYUSCULAS) para que no haya
     duplicados ni por mayusculas/minusculas.
   ===================================================== */

/* CATALOGO DE ESTATUS (se reutiliza en todas las tablas) */
CREATE TABLE CAT_ESTATUS (
    ID_ESTATUS CHAR(2)      NOT NULL,
    DETALLES   VARCHAR(100) NOT NULL,
    CONSTRAINT PK_CAT_ESTATUS     PRIMARY KEY (ID_ESTATUS),
    CONSTRAINT UQ_CAT_ESTATUS_DET UNIQUE (DETALLES),
    CONSTRAINT CK_CAT_ESTATUS_DET CHECK (DETALLES = UPPER(DETALLES) COLLATE utf8mb4_bin)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

/* CATALOGO DE SEXOS */
CREATE TABLE CAT_SEXOS (
    ID_SEXO CHAR(1)     NOT NULL,
    SEXO    VARCHAR(20) NOT NULL,
    CONSTRAINT PK_CAT_SEXOS      PRIMARY KEY (ID_SEXO),
    CONSTRAINT UQ_CAT_SEXOS_SEXO UNIQUE (SEXO),
    CONSTRAINT CK_CAT_SEXOS_SEXO CHECK (SEXO = UPPER(SEXO) COLLATE utf8mb4_bin)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

/* CATALOGO DE CARRERAS (con estatus: nunca se borra una carrera) */
CREATE TABLE CAT_CARRERAS (
    ID_CARRERA INT          NOT NULL,
    CARRERA    VARCHAR(100) NOT NULL,
    ID_ESTATUS CHAR(2)      NOT NULL DEFAULT 'AC',
    CONSTRAINT PK_CAT_CARRERAS         PRIMARY KEY (ID_CARRERA),
    CONSTRAINT UQ_CAT_CARRERAS_CARRERA UNIQUE (CARRERA),
    CONSTRAINT CK_CAT_CARRERAS_CARRERA CHECK (CARRERA = UPPER(CARRERA) COLLATE utf8mb4_bin),
    CONSTRAINT CK_CARRERAS_ESTATUS     CHECK (ID_ESTATUS IN ('AC','IN')),
    CONSTRAINT FK_CARRERAS_ESTATUS     FOREIGN KEY (ID_ESTATUS) REFERENCES CAT_ESTATUS (ID_ESTATUS)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

/* CATALOGO DE MATERIAS (con control de estatus) */
CREATE TABLE CAT_MATERIAS (
    ID_MATERIA INT          NOT NULL,
    MATERIA    VARCHAR(100) NOT NULL,
    ID_ESTATUS CHAR(2)      NOT NULL DEFAULT 'AC',
    CONSTRAINT PK_CAT_MATERIAS         PRIMARY KEY (ID_MATERIA),
    CONSTRAINT UQ_CAT_MATERIAS_MATERIA UNIQUE (MATERIA),
    CONSTRAINT CK_CAT_MATERIAS_MATERIA CHECK (MATERIA = UPPER(MATERIA) COLLATE utf8mb4_bin),
    CONSTRAINT CK_MATERIAS_ESTATUS     CHECK (ID_ESTATUS IN ('AC','IN')),
    CONSTRAINT FK_MATERIAS_ESTATUS     FOREIGN KEY (ID_ESTATUS) REFERENCES CAT_ESTATUS (ID_ESTATUS)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

/* ESTUDIANTES
   - NO_CONTROL numerico autogenerado (AUTO_INCREMENT, empieza en 20260001).  -- MySQL
   - Apellidos separados.
   - Semestre sin catalogo: CHECK 1..12.
   - Borrado logico con ID_ESTATUS ('BA' = baja).
   - CORREO en minusculas (el UNIQUE de MySQL ya no distingue mayusculas). */
CREATE TABLE ESTUDIANTES (
    NO_CONTROL       INT          NOT NULL AUTO_INCREMENT,
    NOMBRE           VARCHAR(50)  NOT NULL,
    APELLIDO_PAT     VARCHAR(50)  NOT NULL,
    APELLIDO_MAT     VARCHAR(50)  NULL,
    CORREO           VARCHAR(100) NOT NULL,
    ID_SEXO          CHAR(1)      NOT NULL,
    ID_CARRERA       INT          NOT NULL,
    PROMEDIO         DECIMAL(4,2) NOT NULL,
    SEMESTRE         TINYINT      NOT NULL,
    FECHA_NACIMIENTO DATE         NOT NULL,                          -- NUEVO (paso 1 de la ventana)
    ID_ESTATUS       CHAR(2)      NOT NULL DEFAULT 'AC',
    CONSTRAINT PK_ESTUDIANTES    PRIMARY KEY (NO_CONTROL),
    CONSTRAINT UQ_EST_CORREO     UNIQUE (CORREO),
    CONSTRAINT CK_EST_NOMBRE     CHECK (REGEXP_LIKE(NOMBRE, '^[[:alpha:]]+( [[:alpha:]]+)*$')),
    CONSTRAINT CK_EST_AP_PAT     CHECK (REGEXP_LIKE(APELLIDO_PAT, '^[[:alpha:]]+( [[:alpha:]]+)*$')),
    CONSTRAINT CK_EST_AP_MAT     CHECK (APELLIDO_MAT IS NULL OR REGEXP_LIKE(APELLIDO_MAT, '^[[:alpha:]]+( [[:alpha:]]+)*$')),
    CONSTRAINT CK_EST_CORREO_MIN CHECK (CORREO = LOWER(CORREO) COLLATE utf8mb4_bin),
    CONSTRAINT CK_EST_CORREO     CHECK (REGEXP_LIKE(CORREO, '^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+[.][A-Za-z]{2,}$')),
    CONSTRAINT CK_EST_PROMEDIO   CHECK (PROMEDIO BETWEEN 0 AND 10),
    CONSTRAINT CK_EST_SEMESTRE   CHECK (SEMESTRE BETWEEN 1 AND 12),
    CONSTRAINT FK_EST_SEXO       FOREIGN KEY (ID_SEXO)    REFERENCES CAT_SEXOS (ID_SEXO),
    CONSTRAINT FK_EST_CARRERA    FOREIGN KEY (ID_CARRERA) REFERENCES CAT_CARRERAS (ID_CARRERA),
    CONSTRAINT FK_EST_ESTATUS    FOREIGN KEY (ID_ESTATUS) REFERENCES CAT_ESTATUS (ID_ESTATUS)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 AUTO_INCREMENT = 20260001;   -- MySQL

/* DOMICILIOS
   Solo calle + codigo postal: municipio y colonia se derivan del CP.
   Se crea despues de ESTUDIANTES porque su PK es tambien FK hacia ella. */
CREATE TABLE DOMICILIOS (
    NO_CONTROL    INT          NOT NULL,
    CALLE         VARCHAR(100) NOT NULL,
    CODIGO_POSTAL CHAR(5)      NOT NULL,
    CONSTRAINT PK_DOMICILIOS     PRIMARY KEY (NO_CONTROL),
    CONSTRAINT CK_DOM_CP         CHECK (REGEXP_LIKE(CODIGO_POSTAL, '^[0-9]{5}$')),
    CONSTRAINT FK_DOM_ESTUDIANTE FOREIGN KEY (NO_CONTROL) REFERENCES ESTUDIANTES (NO_CONTROL)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

/* ESTUDIANTE_MATERIA  (NUEVO: paso 3 de la ventana, "Materias que cursa")
   Llave compuesta: el mismo alumno no puede tener la misma materia dos veces. */
CREATE TABLE ESTUDIANTE_MATERIA (                                    -- NUEVO
    NO_CONTROL INT NOT NULL,
    ID_MATERIA INT NOT NULL,
    CONSTRAINT PK_ESTUDIANTE_MATERIA PRIMARY KEY (NO_CONTROL, ID_MATERIA),
    CONSTRAINT FK_EM_ESTUDIANTE      FOREIGN KEY (NO_CONTROL) REFERENCES ESTUDIANTES (NO_CONTROL),
    CONSTRAINT FK_EM_MATERIA         FOREIGN KEY (ID_MATERIA) REFERENCES CAT_MATERIAS (ID_MATERIA)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;


/* =====================================================
   2, 3 Y 4. INSERTS (catalogos -> estudiante -> domicilio -> materias)
   ===================================================== */

/* CAT_ESTATUS */
INSERT INTO CAT_ESTATUS (ID_ESTATUS, DETALLES) VALUES ('AC', 'ACTIVO');
INSERT INTO CAT_ESTATUS (ID_ESTATUS, DETALLES) VALUES ('IN', 'INACTIVO');
INSERT INTO CAT_ESTATUS (ID_ESTATUS, DETALLES) VALUES ('BA', 'BAJA');
INSERT INTO CAT_ESTATUS (ID_ESTATUS, DETALLES) VALUES ('EG', 'EGRESADO');

/* CAT_SEXOS */
INSERT INTO CAT_SEXOS (ID_SEXO, SEXO) VALUES ('H', 'HOMBRE');
INSERT INTO CAT_SEXOS (ID_SEXO, SEXO) VALUES ('M', 'MUJER');

/* CAT_CARRERAS */
INSERT INTO CAT_CARRERAS (ID_CARRERA, CARRERA) VALUES (1, 'INGENIERIA EN SISTEMAS COMPUTACIONALES');
INSERT INTO CAT_CARRERAS (ID_CARRERA, CARRERA) VALUES (2, 'INGENIERIA INDUSTRIAL');
INSERT INTO CAT_CARRERAS (ID_CARRERA, CARRERA) VALUES (3, 'INGENIERIA EN GESTION EMPRESARIAL');

/* CAT_MATERIAS */
INSERT INTO CAT_MATERIAS (ID_MATERIA, MATERIA) VALUES (1, 'BASES DE DATOS');
INSERT INTO CAT_MATERIAS (ID_MATERIA, MATERIA) VALUES (2, 'PROGRAMACION ORIENTADA A OBJETOS');
INSERT INTO CAT_MATERIAS (ID_MATERIA, MATERIA) VALUES (3, 'REDES DE COMPUTADORAS');

/* ESTUDIANTES primero (NO_CONTROL se genera solo, empieza en 20260001) */
INSERT INTO ESTUDIANTES (NOMBRE, APELLIDO_PAT, APELLIDO_MAT, CORREO, ID_SEXO, ID_CARRERA, PROMEDIO, SEMESTRE, FECHA_NACIMIENTO, ID_ESTATUS)
VALUES ('JUAN', 'PEREZ', 'LOPEZ', 'juan.perez@correo.com', 'H', 1, 9.10, 1, '2006-05-12', 'AC');

INSERT INTO ESTUDIANTES (NOMBRE, APELLIDO_PAT, APELLIDO_MAT, CORREO, ID_SEXO, ID_CARRERA, PROMEDIO, SEMESTRE, FECHA_NACIMIENTO, ID_ESTATUS)
VALUES ('MARIA', 'GARCIA', 'HERNANDEZ', 'maria.garcia@correo.com', 'M', 2, 9.50, 3, '2005-09-03', 'AC');

INSERT INTO ESTUDIANTES (NOMBRE, APELLIDO_PAT, APELLIDO_MAT, CORREO, ID_SEXO, ID_CARRERA, PROMEDIO, SEMESTRE, FECHA_NACIMIENTO, ID_ESTATUS)
VALUES ('CARLOS', 'RAMIREZ', 'SOTO', 'carlos.ramirez@correo.com', 'H', 3, 8.20, 5, '2004-02-21', 'AC');

INSERT INTO ESTUDIANTES (NOMBRE, APELLIDO_PAT, APELLIDO_MAT, CORREO, ID_SEXO, ID_CARRERA, PROMEDIO, SEMESTRE, FECHA_NACIMIENTO, ID_ESTATUS)
VALUES ('ANA', 'MARTINEZ', 'RUIZ', 'ana.martinez@correo.com', 'M', 1, 8.75, 7, '2003-11-08', 'EG');

/* DOMICILIOS despues (el NO_CONTROL generado se toma del estudiante por su correo) */
INSERT INTO DOMICILIOS (NO_CONTROL, CALLE, CODIGO_POSTAL)
SELECT NO_CONTROL, 'AV. REFORMA 123', '06000' FROM ESTUDIANTES WHERE CORREO = 'juan.perez@correo.com';

INSERT INTO DOMICILIOS (NO_CONTROL, CALLE, CODIGO_POSTAL)
SELECT NO_CONTROL, 'CALLE HIDALGO 45', '03100' FROM ESTUDIANTES WHERE CORREO = 'maria.garcia@correo.com';

INSERT INTO DOMICILIOS (NO_CONTROL, CALLE, CODIGO_POSTAL)
SELECT NO_CONTROL, 'AV. UNIVERSIDAD 780', '03020' FROM ESTUDIANTES WHERE CORREO = 'carlos.ramirez@correo.com';

INSERT INTO DOMICILIOS (NO_CONTROL, CALLE, CODIGO_POSTAL)
SELECT NO_CONTROL, 'CALLE MORELOS 16', '55000' FROM ESTUDIANTES WHERE CORREO = 'ana.martinez@correo.com';

/* ESTUDIANTE_MATERIA  (NUEVO; igual que domicilios: el NO_CONTROL se busca por correo) */
INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 1 FROM ESTUDIANTES WHERE CORREO = 'juan.perez@correo.com';
INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 2 FROM ESTUDIANTES WHERE CORREO = 'juan.perez@correo.com';
INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 3 FROM ESTUDIANTES WHERE CORREO = 'maria.garcia@correo.com';
INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 1 FROM ESTUDIANTES WHERE CORREO = 'carlos.ramirez@correo.com';
INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 1 FROM ESTUDIANTES WHERE CORREO = 'ana.martinez@correo.com';
INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 2 FROM ESTUDIANTES WHERE CORREO = 'ana.martinez@correo.com';
INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA)
SELECT NO_CONTROL, 3 FROM ESTUDIANTES WHERE CORREO = 'ana.martinez@correo.com';

COMMIT;


/* =====================================================
   VISTAS PARA REPORTES (encapsulan los JOINs)
   ===================================================== */
CREATE OR REPLACE VIEW V_RPT_ESTUDIANTES AS
SELECT E.NO_CONTROL
      ,CONCAT_WS(' ', E.NOMBRE, E.APELLIDO_PAT, E.APELLIDO_MAT) AS ALUMNO   -- MySQL (antes ||)
      ,S.SEXO
      ,C.CARRERA
      ,E.SEMESTRE
      ,E.PROMEDIO
      ,E.FECHA_NACIMIENTO                                            -- NUEVO
      ,ES.DETALLES AS ESTATUS
      ,D.CALLE AS DOMICILIO
      ,D.CODIGO_POSTAL
  FROM ESTUDIANTES E
  JOIN CAT_SEXOS    S  ON S.ID_SEXO     = E.ID_SEXO
  JOIN CAT_CARRERAS C  ON C.ID_CARRERA  = E.ID_CARRERA
  JOIN CAT_ESTATUS  ES ON ES.ID_ESTATUS = E.ID_ESTATUS
  JOIN DOMICILIOS   D  ON D.NO_CONTROL  = E.NO_CONTROL;

CREATE OR REPLACE VIEW V_RPT_MATERIAS AS
SELECT M.ID_MATERIA
      ,M.MATERIA
      ,ES.DETALLES AS ESTATUS
  FROM CAT_MATERIAS M
  JOIN CAT_ESTATUS  ES ON ES.ID_ESTATUS = M.ID_ESTATUS;


/* =====================================================
   5. CONSULTA DE VERIFICACION
   ===================================================== */
SELECT * FROM V_RPT_ESTUDIANTES ORDER BY NO_CONTROL;
SELECT * FROM V_RPT_MATERIAS    ORDER BY ID_MATERIA;
SELECT * FROM ESTUDIANTE_MATERIA ORDER BY NO_CONTROL, ID_MATERIA;   -- NUEVO


/* =====================================================
   PRUEBAS DE LOS CONSTRAINTS (descomenta para probar; deben FALLAR)
   En MySQL: 1062 = dato repetido, 3819 = no cumple un CHECK.     -- MySQL
   ===================================================== */
-- Duplicado exacto  -> 1062 (UQ_CAT_MATERIAS_MATERIA)
-- INSERT INTO CAT_MATERIAS (ID_MATERIA, MATERIA) VALUES (4, 'BASES DE DATOS');
-- Minusculas        -> 3819 (CK_CAT_MATERIAS_MATERIA)
-- INSERT INTO CAT_MATERIAS (ID_MATERIA, MATERIA) VALUES (5, 'Bases de Datos');
-- Semestre 13       -> 3819 (CK_EST_SEMESTRE)
-- UPDATE ESTUDIANTES SET SEMESTRE = 13 WHERE NO_CONTROL = 20260001;
-- Misma materia 2 veces -> 1062 (PK_ESTUDIANTE_MATERIA)                  -- NUEVO
-- INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA) VALUES (20260001, 1);


/* =====================================================
   6. LAS MISMAS CONSULTAS QUE HACE JAVA (AlumnoDAO), PARA PROBAR AQUI
      Los ? de Java van aqui con valores fijos. Las que modifican datos van
      entre START TRANSACTION y ROLLBACK para no ensuciar la base.
   ===================================================== */
-- SELECT: alumnos que no estan dados de baja (lo que llena la tabla)
-- SELECT E.NO_CONTROL, E.NOMBRE, E.APELLIDO_PAT, E.APELLIDO_MAT, E.CORREO, E.ID_SEXO, S.SEXO,
--        E.ID_CARRERA, C.CARRERA, E.SEMESTRE, E.PROMEDIO, E.FECHA_NACIMIENTO, ES.DETALLES AS ESTATUS,
--        D.CALLE, D.CODIGO_POSTAL
--   FROM ESTUDIANTES E
--   JOIN CAT_SEXOS    S  ON S.ID_SEXO     = E.ID_SEXO
--   JOIN CAT_CARRERAS C  ON C.ID_CARRERA  = E.ID_CARRERA
--   JOIN CAT_ESTATUS  ES ON ES.ID_ESTATUS = E.ID_ESTATUS
--   LEFT JOIN DOMICILIOS D ON D.NO_CONTROL = E.NO_CONTROL
--  WHERE E.ID_ESTATUS <> 'BA'
--  ORDER BY E.NO_CONTROL;
--
-- INSERT (alta): Java toma el NO_CONTROL generado con getGeneratedKeys()
-- START TRANSACTION;
-- INSERT INTO ESTUDIANTES (NOMBRE, APELLIDO_PAT, APELLIDO_MAT, CORREO, ID_SEXO, ID_CARRERA, PROMEDIO, SEMESTRE, FECHA_NACIMIENTO)
-- VALUES ('LUIS', 'ESTRADA', NULL, 'luis.estrada@correo.com', 'H', 1, 8.50, 2, '2006-01-15');
-- INSERT INTO DOMICILIOS (NO_CONTROL, CALLE, CODIGO_POSTAL) VALUES (LAST_INSERT_ID(), 'AV. JUAREZ 10', '50050');
-- ROLLBACK;
--
-- UPDATE (edicion): el NO_CONTROL no se cambia
-- START TRANSACTION;
-- UPDATE ESTUDIANTES SET PROMEDIO = 9.80, SEMESTRE = 2 WHERE NO_CONTROL = 20260001 AND ID_ESTATUS <> 'BA';
-- UPDATE DOMICILIOS  SET CALLE = 'AV. REFORMA 200', CODIGO_POSTAL = '06000' WHERE NO_CONTROL = 20260001;
-- ROLLBACK;
--
-- BAJA LOGICA (no se borra nada)
-- START TRANSACTION;
-- UPDATE ESTUDIANTES SET ID_ESTATUS = 'BA' WHERE NO_CONTROL = 20260001 AND ID_ESTATUS <> 'BA';
-- ROLLBACK;
