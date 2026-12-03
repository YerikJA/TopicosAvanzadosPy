# Cambios: CRUD con base de datos, hilos y alta en 3 pasos

## Base de datos: MySQL 8.4 en Aiven
1. Elige UNO de los dos scripts de la carpeta `sql/` y ejecútalo en Aiven (`avnadmin`, base `defaultdb`; desde NetBeans > Services > la conexión > Execute Command):
   - **`Complemento_BD_existente.sql`** (recomendado si ya tienen sus alumnos cargados): **no borra nada**. Solo agrega lo que falta: la columna `FECHA_NACIMIENTO` y la tabla `ESTUDIANTE_MATERIA`, y llena fecha y materias de los 4 alumnos de ejemplo. Se puede ejecutar varias veces.
   - **`Script_U3_Azul_OK_2.sql`**: borra y crea todo desde cero (el No. de control empieza en 20260001).
2. `config.properties` apunta a ese mismo Aiven (se le agregó `connectTimeout=10000` para que avise en 10 s si no hay conexión).
3. En NetBeans haz **Clean and Build** del proyecto padre. Se usa el driver `mysql-connector-j` que ya estaba en el `pom.xml`.

## 1. Los dos scripts
`Script_U3_Azul_OK_2.sql` es el script del equipo (`Script_U3_Azul_OK_1`) **pasado a MySQL 8.4**, con 2 agregados (marcados `-- NUEVO`). Lo que cambió por ser MySQL está marcado `-- MySQL`:
- `VARCHAR2`→`VARCHAR`, `NUMBER`→`INT`/`DECIMAL(4,2)`/`TINYINT`; `IDENTITY`→`AUTO_INCREMENT = 20260001`.
- Las llaves foráneas van al final de cada tabla: MySQL 8.4 ignora el `REFERENCES` escrito junto a la columna (no marca error, pero no revisa nada).
- MySQL no permite `CHECK` sobre una columna `AUTO_INCREMENT`, por eso `CK_EST_NOCONTROL` ya no está (el contador siempre da 8 dígitos).
- MySQL compara sin distinguir mayúsculas, así que los `CHECK` de "todo en mayúsculas/minúsculas" usan `COLLATE utf8mb4_bin`; si no, no harían nada.
- No hay `CONN`/`CREATE USER`: en Aiven se trabaja con `avnadmin` y `defaultdb`. En la vista, `||` se cambió por `CONCAT_WS`.

La comparación completa con `script_base_acomodado` está al inicio del archivo.

| | script_base_acomodado | Script_U3_Azul_OK_1 (se usó este) |
|---|---|---|
| No. de control | lo escribe el usuario | **lo genera la base** (empieza en 20260001) |
| Sexo / semestre | opcionales | obligatorios |
| Domicilio | calle, num. ext., num. int., CP | **calle con número + CP** |
| Fecha de nacimiento | sí | no → **se agregó** (la pide el paso 1) |
| Materias por alumno | ESTUDIANTE_MATERIA | no → **se agregó** (las pide el paso 3) |


## 2. CRUD en `AlumnoDAO` (sin procedimientos almacenados)
- **SELECT**: `consultarAlumnos()` trae todo con 2 consultas. También se conservan `consultarPorCarrera()` y `consultarMaterias()` de las guías.
- **INSERT**: `insertar()` guarda en ESTUDIANTES, DOMICILIOS y ESTUDIANTE_MATERIA dentro de **una transacción**. Devuelve el No. de control generado (`RETURN_GENERATED_KEYS`).
- Las fechas viajan como `LocalDate`, así el conector de MySQL no las recorre un día por la zona horaria del servidor de Aiven.
- **UPDATE**: `actualizar()` cambia las mismas 3 tablas, también en transacción. El No. de control no se modifica.
- **DELETE**: `darBaja()` hace una **baja lógica** (`ID_ESTATUS = 'BA'`): el alumno deja de verse, pero sus datos se conservan.
- El proyecto no tenía procedimientos almacenados. El de TP_U4_C (`SP_INSERTAR_ALUMNO`) **no** se copió: se reemplazó con INSERT normales.
- `AlumnoController` antes guardaba en una lista en memoria; ahora llama al DAO.
- `MensajesError` traduce los errores de MySQL (1062 repetido, 3819 CHECK, 1452 llave foránea, 1045 contraseña, sin conexión...) a español claro. Por ejemplo: "Ese correo ya está registrado".

## 3. Hilos (SwingWorker, como en TP_U4_C)
| Dónde | Qué corre en otro hilo | Qué ve el usuario |
|---|---|---|
| VtnAdministrador al abrir | catálogos + alumnos | "CARGANDO..."; si falla: "NO SE PUDO CONECTAR" + botón **Reintentar** |
| Después de alta/edición | recargar la lista | "Actualizando la lista..." |
| PnlAlumno (alta) | INSERT | botón "Guardando..." y campos bloqueados |
| PnlEdicion (edición) | UPDATE | igual |
| Dar de baja | UPDATE de estatus | cursor de espera |
| Reporte PDF | escribir el archivo | botón "Generando..." y después "¿Abrir el PDF?" |

Los filtros **no** usan hilos: trabajan sobre la lista ya cargada, por eso responden al instante.

## 4. Pantallas
- **Siempre se ven los alumnos de la base**, aunque todavía no se haya ejecutado el complemento. El programa revisa la base al abrir:
  - Si le falta `FECHA_NACIMIENTO` o `ESTUDIANTE_MATERIA`, igual muestra la lista.
  - Arriba aparece una franja amarilla que dice qué falta y qué archivo ejecutar, con el botón **«Ya lo ejecuté: revisar de nuevo»**.
  - **Nuevo alumno** y **Editar** avisan *antes* de empezar a capturar, no al final.
- **Ningún botón ni filtro se apaga.** Un botón gris no le dice nada a quien usa el programa por primera vez. Ahora todos están siempre activos y, si falta algo, **explican qué hacer**:
  - **Editar / Dar de baja sin elegir alumno**: "Primero elige al alumno que quieres editar: haz clic en su renglón de la tabla…". Si no hay alumnos, sugiere "Nuevo alumno"; si los filtros los esconden, sugiere "Limpiar".
  - **Reporte PDF con la tabla vacía**: dice por qué saldría vacío y qué hacer.
  - **Mientras cargan los datos o sin conexión**: pide esperar o pulsar "Reintentar".
  - **Con el alta abierta**: cualquier botón o filtro funciona. Si ya escribiste algo, primero pregunta "¿Quieres salir y perderlos?"; si no escribiste nada, sale directo.
  - **Edición**: "Guardar cambios" siempre se puede pulsar; si no cambiaste nada, lo avisa. "Deshacer cambios" aparece solo cuando hay algo que deshacer.
  - Lo único que se bloquea es el segundo que dura "Guardando...", para que no se guarde dos veces el mismo alumno.
- **Al abrir se ven todos los alumnos** (antes había que elegir un filtro). Si la base no responde o le falta algo, se dice exactamente qué y hay un botón **Reintentar**. Por ejemplo: "A la base de datos le falta la columna FECHA_NACIMIENTO. Ejecuta Complemento_BD_existente.sql".
- **Después de guardar un alumno** se pregunta qué sigue:
  - **Ver la lista de alumnos** (opción por defecto: basta Enter, y también si se cierra con la X): regresa a la lista con el alumno nuevo seleccionado y su ficha a la vista.
  - **Registrar otro alumno**: deja el formulario limpio en el paso 1, con un aviso verde del que se guardó. Para salir: **Cerrar**.
- **Alta en 3 pasos** (como en las imágenes): datos personales → domicilio → datos académicos. Cada paso tiene una barra con su nombre y una línea de ayuda. "Siguiente" solo avanza si el paso está bien. Si no, marca en rojo qué corregir y pone el cursor ahí.
- Los mensajes dicen **cómo** corregir, no solo que algo está mal. Por ejemplo: "Deben ser 5 números (llevas 3)" o "Falta el número de la casa (ej. Av. Reforma 123, o S/N)".
- Al guardar se muestra el **No. de control asignado**.
- **Edición dentro de la misma ventana** (`PnlEdicion`; ya no hay ventana emergente, `DlgAlumno` se eliminó). Al pulsar Editar, doble clic o Enter sobre un alumno:
  - El formulario ocupa el lugar de la tabla, con las 3 secciones (datos personales, domicilio, datos académicos) en una sola pantalla y accesos **"Ir a:"** para saltar a cada una.
  - La ficha de la derecha se queda mostrando **"ASÍ ESTÁ GUARDADO"**, para comparar.
  - Cada campo que cambias se pone en ámbar con lo que tenía antes, por ejemplo **"· CAMBIÓ (ANTES: 50050)"**. Abajo se resume, por ejemplo "3 cambios sin guardar: C.P., Semestre, Promedio".
  - Si algo está mal se marca en rojo y la pantalla baja hasta ahí. Con Tab, la pantalla sigue al cursor.
  - Al guardar o cancelar regresas a la lista con el alumno seleccionado y un aviso verde "Cambios guardados".
  - Alta y edición comparten la interfaz `FormularioIncrustado`, así la ventana pregunta antes de salir de cualquiera de las dos.
- **Ficha**: el promedio va en un recuadro arriba. También muestra estatus, semestre, sexo, edad y domicilio.
- **Tabla**: se agregó la columna Semestre. Los promedios menores a 7 salen en rojo, y si un texto no cabe, se ve completo al pasar el mouse.
- El promedio ahora va de **0 a 10** en todo el programa (formulario, filtro y base de datos).
- Los combos ya no se pintan azul grisáceo al tener el cursor, y usan letra normal.

## Archivos tocados
`sql/Script_U3_Azul_OK_2.sql` y `sql/Complemento_BD_existente.sql` (nuevos, MySQL 8.4) · `config.properties` (Aiven + connectTimeout) ·
`model/` Alumno, AlumnoResumen, **Domicilio**, **Sexo** · `database/` AlumnoDAO, CatalogoDAO, Conexion ·
`controller/` AlumnoController, CatalogoController · `exception/MensajesError` · `utils/Pdf` ·
`views/` VtnAdministrador, PnlAlumno, **PnlEdicion**, **FormularioIncrustado**, **FormAlumno** (los campos y reglas que comparten el alta y la edición) ·
`validacion-alumno/ValidadorAlumno` (las mismas reglas que los CHECK del script).
