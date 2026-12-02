package database;

import exception.AppException;
import exception.MensajesError;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import model.Alumno;
import model.AlumnoResumen;
import model.Domicilio;
import model.ItemCatalogo;
import model.Sexo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * CRUD de alumnos sobre el script del equipo (sql/Script_U3_Azul_OK_2.sql).
 *
 * SIN procedimientos almacenados: cada operación es SQL normal con
 * PreparedStatement. Las que tocan varias tablas (alta y edición) van en una
 * TRANSACCIÓN: si algo falla se hace rollback y no queda nada a medias.
 *
 * 1) SELECT ..... consultarPorCarrera, consultarMaterias, consultarAlumnos
 * 2) INSERT ..... insertar (ESTUDIANTES + DOMICILIOS + ESTUDIANTE_MATERIA)
 * 3) UPDATE ..... actualizar (mismas 3 tablas)
 * 4) DELETE ..... darBaja (baja LÓGICA: ID_ESTATUS = 'BA')
 *
 * Notas:
 * - Base: MySQL 8.4 en Aiven.
 * - NO_CONTROL es INT AUTO_INCREMENT: MySQL lo genera; Java lo recupera con
 * getGeneratedKeys().
 * - Las fechas se mandan como LocalDate (setObject) para que el conector no
 * las mueva un día por la zona horaria del servidor.
 * - Estos métodos tardan (van a la red), por eso las ventanas los llaman
 * dentro de un SwingWorker y no en el hilo de la interfaz.
 *
 * @author yerik
 */
public class AlumnoDAO
{

    private static final Logger log = LoggerFactory.getLogger(AlumnoDAO.class);

    /**
     * Si la base aún no tiene FECHA_NACIMIENTO o ESTUDIANTE_MATERIA (no se ha
     * ejecutado sql/Complemento_BD_existente.sql), aquí queda qué falta. Así
     * los alumnos SE VEN igual, y solo alta/edición piden actualizar la base.
     * null = la base está completa.
     */
    private String faltaEnBase = null;

    public String getFaltaEnBase()
    {
        return faltaEnBase;
    }

    /** Revisa (con los metadatos de la conexión) si existen la columna y la tabla nuevas. */
    private void revisarBase(Connection con) throws SQLException
    {
        DatabaseMetaData md = con.getMetaData();
        boolean fecha, materias;
        try (ResultSet rs = md.getColumns(con.getCatalog(), null, "ESTUDIANTES", "FECHA_NACIMIENTO"))
        {
            fecha = rs.next();
        }
        try (ResultSet rs = md.getTables(con.getCatalog(), null, "ESTUDIANTE_MATERIA", null))
        {
            materias = rs.next();
        }
        List<String> falta = new ArrayList<>();
        if (!fecha)
        {
            falta.add("la columna FECHA_NACIMIENTO");
        }
        if (!materias)
        {
            falta.add("la tabla ESTUDIANTE_MATERIA");
        }
        faltaEnBase = falta.isEmpty() ? null : String.join(" y ", falta);
    }

    /** Antes de guardar: si falta algo en la base, se explica qué hacer (no un error de SQL). */
    private void exigirBaseCompleta(Connection con) throws SQLException, AppException
    {
        revisarBase(con);
        if (faltaEnBase != null)
        {
            throw new AppException("Para guardar alumnos, a la base de datos le falta " + faltaEnBase + ". "
                    + MensajesError.ACTUALIZAR_BD);
        }
    }

    // =====================================================================
    // 1) SELECT
    // =====================================================================

    /** Guía B1-A: alumnos de una carrera (sin los dados de baja). */
    public List<AlumnoResumen> consultarPorCarrera(int idCarrera) throws AppException
    {
        List<AlumnoResumen> lista = new ArrayList<>();

        String sql = "SELECT E.NO_CONTROL, E.NOMBRE, E.APELLIDO_PAT, E.APELLIDO_MAT, "
                + "E.CORREO, C.CARRERA "
                + "FROM ESTUDIANTES E "
                + "JOIN CAT_CARRERAS C ON C.ID_CARRERA = E.ID_CARRERA "
                + "WHERE E.ID_CARRERA = ? AND E.ID_ESTATUS <> 'BA' "
                + "ORDER BY E.NO_CONTROL";

        try (Connection con = Conexion.obtenerConexion(); PreparedStatement ps = con.prepareStatement(sql))
        {
            ps.setInt(1, idCarrera);
            try (ResultSet rs = ps.executeQuery())
            {
                while (rs.next())
                {
                    lista.add(new AlumnoResumen(rs.getString("NO_CONTROL"),
                            nombreCompleto(rs),
                            rs.getString("CORREO"),
                            rs.getString("CARRERA")));
                }
            }
        } catch (SQLException e)
        {
            throw new AppException(MensajesError.traducir(e), e);
        }
        return lista;
    }

    /** Guía B1-B: materias que cursa un alumno. */
    public List<ItemCatalogo> consultarMaterias(String noControl) throws AppException
    {
        List<ItemCatalogo> materias = new ArrayList<>();

        String sql = "SELECT M.ID_MATERIA, M.MATERIA "
                + "FROM ESTUDIANTE_MATERIA EM "
                + "JOIN CAT_MATERIAS M ON M.ID_MATERIA = EM.ID_MATERIA "
                + "WHERE EM.NO_CONTROL = ? "
                + "ORDER BY M.MATERIA";

        try (Connection con = Conexion.obtenerConexion(); PreparedStatement ps = con.prepareStatement(sql))
        {
            ps.setInt(1, numero(noControl));
            try (ResultSet rs = ps.executeQuery())
            {
                while (rs.next())
                {
                    materias.add(new ItemCatalogo(rs.getInt("ID_MATERIA"), rs.getString("MATERIA")));
                }
            }
        } catch (SQLException e)
        {
            throw new AppException(MensajesError.traducir(e), e);
        }
        return materias;
    }

    /**
     * Para la ventana: todos los alumnos (sin bajas) con TODO lo que muestran
     * la tabla y la ficha (sexo, carrera, domicilio, materias...). Son 2
     * consultas en total, no una por alumno.
     */
    public List<Alumno> consultarAlumnos() throws AppException
    {
        String sqlMaterias = "SELECT EM.NO_CONTROL, M.ID_MATERIA, M.MATERIA "
                + "FROM ESTUDIANTE_MATERIA EM "
                + "JOIN CAT_MATERIAS M ON M.ID_MATERIA = EM.ID_MATERIA "
                + "ORDER BY M.MATERIA";
        String sqlAlumnos = "SELECT E.NO_CONTROL, E.NOMBRE, E.APELLIDO_PAT, E.APELLIDO_MAT, E.CORREO, "
                + "E.ID_SEXO, S.SEXO, E.ID_CARRERA, C.CARRERA, E.SEMESTRE, E.PROMEDIO, "
                + "%FECHA% AS FECHA_NACIMIENTO, ES.DETALLES AS ESTATUS, D.CALLE, D.CODIGO_POSTAL "
                + "FROM ESTUDIANTES E "
                + "LEFT JOIN CAT_SEXOS S ON S.ID_SEXO = E.ID_SEXO "   // LEFT: si alguno no tiene sexo, igual aparece
                + "JOIN CAT_CARRERAS C ON C.ID_CARRERA = E.ID_CARRERA "
                + "JOIN CAT_ESTATUS ES ON ES.ID_ESTATUS = E.ID_ESTATUS "
                + "LEFT JOIN DOMICILIOS D ON D.NO_CONTROL = E.NO_CONTROL "
                + "WHERE E.ID_ESTATUS <> 'BA' "
                + "ORDER BY E.NO_CONTROL";

        Map<String, List<ItemCatalogo>> materiasPorAlumno = new HashMap<>();
        List<Alumno> lista = new ArrayList<>();

        try (Connection con = Conexion.obtenerConexion())
        {
            // si la base aún no se actualizó, se leen los alumnos sin fecha ni materias
            revisarBase(con);
            boolean hayFecha = faltaEnBase == null || !faltaEnBase.contains("FECHA_NACIMIENTO");
            boolean hayMaterias = faltaEnBase == null || !faltaEnBase.contains("ESTUDIANTE_MATERIA");
            sqlAlumnos = sqlAlumnos.replace("%FECHA%", hayFecha ? "E.FECHA_NACIMIENTO" : "NULL");

            if (hayMaterias)
            {
                try (PreparedStatement ps = con.prepareStatement(sqlMaterias); ResultSet rs = ps.executeQuery())
                {
                    while (rs.next())
                    {
                        materiasPorAlumno
                                .computeIfAbsent(rs.getString("NO_CONTROL"), k -> new ArrayList<>())
                                .add(new ItemCatalogo(rs.getInt("ID_MATERIA"), rs.getString("MATERIA")));
                    }
                }
            }
            try (PreparedStatement ps = con.prepareStatement(sqlAlumnos); ResultSet rs = ps.executeQuery())
            {
                while (rs.next())
                {
                    String noControl = rs.getString("NO_CONTROL");
                    Domicilio domicilio = rs.getString("CALLE") == null ? null
                            : new Domicilio(rs.getString("CALLE"), rs.getString("CODIGO_POSTAL"));
                    Alumno alumno = new Alumno(noControl,
                            rs.getString("NOMBRE"),
                            rs.getString("APELLIDO_PAT"),
                            rs.getString("APELLIDO_MAT"),
                            rs.getString("CORREO"),
                            rs.getString("ID_SEXO") == null ? null
                                    : new Sexo(rs.getString("ID_SEXO").trim(), rs.getString("SEXO")),
                            new ItemCatalogo(rs.getInt("ID_CARRERA"), rs.getString("CARRERA")),
                            rs.getInt("SEMESTRE"),
                            rs.getDouble("PROMEDIO"),
                            fecha(rs),
                            materiasPorAlumno.getOrDefault(noControl, new ArrayList<>()),
                            domicilio);
                    alumno.setEstatus(rs.getString("ESTATUS"));
                    lista.add(alumno);
                }
            }
        } catch (SQLException e)
        {
            throw new AppException(MensajesError.traducir(e), e);
        }
        return lista;
    }

    // =====================================================================
    // 2) INSERT
    // =====================================================================

    /**
     * Guía C3: estudiante + domicilio + materias en UNA transacción.
     *
     * @return el No. de control que generó MySQL.
     */
    public String insertar(Alumno alumno) throws AppException
    {
        String sqlEstudiante = "INSERT INTO ESTUDIANTES "
                + "(NOMBRE, APELLIDO_PAT, APELLIDO_MAT, CORREO, ID_SEXO, "
                + "ID_CARRERA, PROMEDIO, SEMESTRE, FECHA_NACIMIENTO) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
        String sqlDomicilio = "INSERT INTO DOMICILIOS (NO_CONTROL, CALLE, CODIGO_POSTAL) VALUES (?, ?, ?)";
        String sqlMateria = "INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA) VALUES (?, ?)";

        try (Connection con = Conexion.obtenerConexion())
        {
            exigirBaseCompleta(con);
            con.setAutoCommit(false);

            // RETURN_GENERATED_KEYS = "devuélveme el AUTO_INCREMENT que se generó"
            try (PreparedStatement psEst = con.prepareStatement(sqlEstudiante, Statement.RETURN_GENERATED_KEYS);
                    PreparedStatement psDom = con.prepareStatement(sqlDomicilio);
                    PreparedStatement psMat = con.prepareStatement(sqlMateria))
            {
                // NOMBRE, APELLIDO_PAT, APELLIDO_MAT, CORREO, ID_SEXO, ID_CARRERA, PROMEDIO, SEMESTRE, FECHA_NACIMIENTO
                //    1         2             3          4        5          6          7         8            9
                llenarDatos(psEst, alumno, 1);
                psEst.executeUpdate();

                String noControl;
                try (ResultSet llaves = psEst.getGeneratedKeys())
                {
                    if (!llaves.next())
                    {
                        throw new SQLException("MySQL no devolvió el No. de control generado.");
                    }
                    noControl = llaves.getString(1);
                }
                alumno.setNo_control(noControl);

                insertarDomicilio(psDom, alumno);
                insertarMaterias(psMat, alumno);

                con.commit();
                log.info("INSERT alumno {} con No. de control {}", alumno.getNombre(), noControl);
                return noControl;
            } catch (SQLException e)
            {
                con.rollback();
                alumno.setNo_control(null);
                throw e;
            }
        } catch (SQLException e)
        {
            throw new AppException(MensajesError.traducir(e), e);
        }
    }

    // =====================================================================
    // 3) UPDATE
    // =====================================================================

    /**
     * Actualiza datos, domicilio y materias (el No. de control NO se cambia:
     * es la llave). Las materias se reemplazan: se borran las que tenía y se
     * insertan las marcadas. Todo en una transacción.
     *
     * @return false si no existe ese alumno (o ya está dado de baja).
     */
    public boolean actualizar(Alumno alumno) throws AppException
    {
        String sqlEstudiante = "UPDATE ESTUDIANTES SET "
                + "NOMBRE = ?, APELLIDO_PAT = ?, APELLIDO_MAT = ?, CORREO = ?, ID_SEXO = ?, "
                + "ID_CARRERA = ?, PROMEDIO = ?, SEMESTRE = ?, FECHA_NACIMIENTO = ? "
                + "WHERE NO_CONTROL = ? AND ID_ESTATUS <> 'BA'";
        String sqlDomicilio = "UPDATE DOMICILIOS SET CALLE = ?, CODIGO_POSTAL = ? WHERE NO_CONTROL = ?";
        String sqlNuevoDomicilio = "INSERT INTO DOMICILIOS (NO_CONTROL, CALLE, CODIGO_POSTAL) VALUES (?, ?, ?)";
        String sqlBorrarMaterias = "DELETE FROM ESTUDIANTE_MATERIA WHERE NO_CONTROL = ?";
        String sqlMateria = "INSERT INTO ESTUDIANTE_MATERIA (NO_CONTROL, ID_MATERIA) VALUES (?, ?)";

        try (Connection con = Conexion.obtenerConexion())
        {
            exigirBaseCompleta(con);
            con.setAutoCommit(false);

            try (PreparedStatement psEst = con.prepareStatement(sqlEstudiante);
                    PreparedStatement psDom = con.prepareStatement(sqlDomicilio);
                    PreparedStatement psNuevoDom = con.prepareStatement(sqlNuevoDomicilio);
                    PreparedStatement psBorrar = con.prepareStatement(sqlBorrarMaterias);
                    PreparedStatement psMat = con.prepareStatement(sqlMateria))
            {
                // posiciones 1..9 = datos, 10 = NO_CONTROL del WHERE
                llenarDatos(psEst, alumno, 1);
                psEst.setInt(10, numero(alumno.getNo_control()));
                if (psEst.executeUpdate() == 0)
                {
                    con.rollback();
                    return false;
                }

                // domicilio: se actualiza; si el alumno no tenía, se inserta
                Domicilio d = alumno.getDomicilio();
                psDom.setString(1, d.getCalle());
                psDom.setString(2, d.getCodigoPostal());
                psDom.setInt(3, numero(alumno.getNo_control()));
                if (psDom.executeUpdate() == 0)
                {
                    insertarDomicilio(psNuevoDom, alumno);
                }

                psBorrar.setInt(1, numero(alumno.getNo_control()));
                psBorrar.executeUpdate();
                insertarMaterias(psMat, alumno);

                con.commit();
                log.info("UPDATE alumno {}", alumno.getNo_control());
                return true;
            } catch (SQLException e)
            {
                con.rollback();
                throw e;
            }
        } catch (SQLException e)
        {
            throw new AppException(MensajesError.traducir(e), e);
        }
    }

    // =====================================================================
    // 4) DELETE  (baja LÓGICA)
    // =====================================================================

    /**
     * Da de baja al alumno: ID_ESTATUS = 'BA'. No se borra nada; así se
     * conserva su historial (materias, domicilio) y su No. de control no se
     * reutiliza.
     *
     * @return false si no existe o ya estaba dado de baja.
     */
    public boolean darBaja(String noControl) throws AppException
    {
        String sql = "UPDATE ESTUDIANTES SET ID_ESTATUS = 'BA' "
                + "WHERE NO_CONTROL = ? AND ID_ESTATUS <> 'BA'";

        try (Connection con = Conexion.obtenerConexion(); PreparedStatement ps = con.prepareStatement(sql))
        {
            ps.setInt(1, numero(noControl));
            boolean ok = ps.executeUpdate() > 0;
            log.info("BAJA alumno {}: {}", noControl, ok);
            return ok;
        } catch (SQLException e)
        {
            throw new AppException(MensajesError.traducir(e), e);
        }
    }

    // =====================================================================
    // AUXILIARES (los usan INSERT y UPDATE)
    // =====================================================================

    /**
     * Llena NOMBRE, APELLIDO_PAT, APELLIDO_MAT, CORREO, ID_SEXO, ID_CARRERA,
     * PROMEDIO, SEMESTRE y FECHA_NACIMIENTO (9 parámetros seguidos) a partir
     * de la posición indicada.
     */
    private static void llenarDatos(PreparedStatement ps, Alumno a, int desde) throws SQLException
    {
        ps.setString(desde, a.getNombres());
        ps.setString(desde + 1, a.getApellidoPat());
        if (a.getApellidoMat() == null || a.getApellidoMat().isBlank())
        {
            ps.setNull(desde + 2, Types.VARCHAR);                   // es opcional
        } else
        {
            ps.setString(desde + 2, a.getApellidoMat());
        }
        ps.setString(desde + 3, a.getCorreo().trim().toLowerCase()); // la tabla exige minúsculas
        ps.setString(desde + 4, a.getSexo().getId());
        ps.setInt(desde + 5, a.getCarerra().getId());
        ps.setDouble(desde + 6, a.getPromedio());
        ps.setInt(desde + 7, a.getSemestre());
        // LocalDate = solo la fecha, sin hora: no se recorre por zona horaria
        ps.setObject(desde + 8, new java.sql.Date(a.getFechaNaciomiento().getTime()).toLocalDate());
    }

    private static void insertarDomicilio(PreparedStatement psDom, Alumno a) throws SQLException
    {
        psDom.setInt(1, numero(a.getNo_control()));
        psDom.setString(2, a.getDomicilio().getCalle());
        psDom.setString(3, a.getDomicilio().getCodigoPostal());
        psDom.executeUpdate();
    }

    /** Inserta todas las materias de una vez (batch = un solo viaje a la BD). */
    private static void insertarMaterias(PreparedStatement psMat, Alumno a) throws SQLException
    {
        for (ItemCatalogo materia : a.getMaterias())
        {
            psMat.setInt(1, numero(a.getNo_control()));
            psMat.setInt(2, materia.getId());
            psMat.addBatch();
        }
        if (!a.getMaterias().isEmpty())
        {
            psMat.executeBatch();
        }
    }

    /** "NOMBRE APELLIDO_PAT APELLIDO_MAT" sin espacios de sobra. */
    private static String nombreCompleto(ResultSet rs) throws SQLException
    {
        StringBuilder sb = new StringBuilder();
        for (String parte : new String[]
        {
            rs.getString("NOMBRE"), rs.getString("APELLIDO_PAT"), rs.getString("APELLIDO_MAT")
        })
        {
            if (parte != null && !parte.isBlank())
            {
                sb.append(sb.length() > 0 ? " " : "").append(parte.trim());
            }
        }
        return sb.toString();
    }

    /** FECHA_NACIMIENTO leída como LocalDate (sin zona horaria). */
    private static java.util.Date fecha(ResultSet rs) throws SQLException
    {
        java.time.LocalDate f = rs.getObject("FECHA_NACIMIENTO", java.time.LocalDate.class);
        return f == null ? null : java.sql.Date.valueOf(f);
    }

    /** NO_CONTROL es INT en la tabla; en Java se maneja como texto. */
    private static int numero(String noControl) throws SQLException
    {
        try
        {
            return Integer.parseInt(noControl.trim());
        } catch (NumberFormatException | NullPointerException e)
        {
            throw new SQLException("No. de control inválido: " + noControl);
        }
    }
}
