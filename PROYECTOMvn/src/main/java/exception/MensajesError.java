package exception;

import java.sql.SQLException;

/**
 * Convierte los errores de Oracle 19c en mensajes que entiende cualquier persona.
 */
public class MensajesError
{

    public static final String SIN_CONEXION = "No hay conexión con la base de datos Oracle 19c. "
            + "Verifica que el servicio y el listener estén iniciados (localhost:1522/orcl19c).";

    /** Las vistas buscan esta constante para avisar si falta algo en el esquema. */
    public static final String ACTUALIZAR_BD = "Verifica que hayas ejecutado el script de Oracle 19c "
            + "para el usuario TP_U3_AD.";

    public static String traducir(Exception e)
    {
        if (e instanceof SQLException)
        {
            SQLException sqlEx = (SQLException) e;
            String detalle = sqlEx.getMessage() == null ? "" : sqlEx.getMessage().toUpperCase();

            switch (sqlEx.getErrorCode())
            {
                case 1017:  // ORA-01017: invalid username/password
                    return "El usuario o la contraseña de Oracle son incorrectos (revisa Conexion.java).";

                case 1045:  // ORA-01045: user lacks CREATE SESSION privilege
                    return "El usuario TP_U3_AD no tiene permiso para iniciar sesión (CREATE SESSION).";

                case 1:     // ORA-00001: unique constraint violated (UNIQUE / PRIMARY KEY)
                    if (detalle.contains("UQ_EST_CORREO"))
                    {
                        return "Ese correo ya está registrado con otro alumno. Escribe uno diferente.";
                    }
                    if (detalle.contains("PK_ESTUDIANTE_MATERIA") || detalle.contains("ESTUDIANTE_MATERIA"))
                    {
                        return "Una materia está repetida en la lista del alumno.";
                    }
                    if (detalle.contains("PK_ESTUDIANTES") || detalle.contains("ESTUDIANTES"))
                    {
                        return "El número de control ya se encuentra registrado.";
                    }
                    return "Ya existe un registro con los datos ingresados.";

                case 2290:  // ORA-02290: check constraint violated
                    if (detalle.contains("CK_EST_CORREO"))
                    {
                        return "El correo no tiene un formato válido (ej. usuario@dominio.com).";
                    }
                    if (detalle.contains("CK_EST_NOMBRE") || detalle.contains("CK_EST_AP_"))
                    {
                        return "El nombre y los apellidos solo pueden llevar letras y espacios.";
                    }
                    if (detalle.contains("CK_DOM_CP"))
                    {
                        return "El código postal debe tener 5 números.";
                    }
                    if (detalle.contains("CK_EST_PROMEDIO"))
                    {
                        return "El promedio debe estar entre 0 y 10.";
                    }
                    if (detalle.contains("CK_EST_SEMESTRE"))
                    {
                        return "El semestre debe estar entre 1 y 12.";
                    }
                    if (detalle.contains("CK_EST_NOCONTROL"))
                    {
                        return "El número de control debe tener 8 dígitos.";
                    }
                    return "Uno de los datos ingresados no cumple con los valores permitidos.";

                case 1400:  // ORA-01400: cannot insert NULL into (...)
                    return "Falta un dato obligatorio.";

                case 2291:  // ORA-02291: integrity constraint violated - parent key not found (FK)
                case 2292:  // ORA-02292: child record found
                    return "Una carrera, materia, sexo o estatus elegido ya no existe en el catálogo. "
                            + "Cierra y vuelve a abrir la ventana.";

                case 12899: // ORA-12899: value too large for column
                    return "Uno de los textos es demasiado largo.";

                case 1438:  // ORA-01438: value larger than specified precision allowed
                    return "Un número está fuera del rango permitido.";

                case 942:   // ORA-00942: table or view does not exist
                    return "Falta una tabla o vista en el esquema TP_U3_AD. " + ACTUALIZAR_BD;

                case 904:   // ORA-00904: invalid identifier (columna no existe)
                    return "Falta una columna en la base de datos. " + ACTUALIZAR_BD;

                case 12541: // ORA-12541: TNS:no listener
                case 12514: // ORA-12514: TNS:listener does not currently know of service
                case 12505: // ORA-12505: TNS:listener does not currently know of SID
                case 17002: // IO Error: The Network Adapter could not establish the connection
                case 17008: // Closed Connection
                    return SIN_CONEXION;
            }

            if (detalle.contains("NO SUITABLE DRIVER"))
            {
                return "Falta el driver de Oracle (ojdbc11). Haz Clean and Build para que Maven lo descargue.";
            }
            if (sqlEx.getSQLState() != null && sqlEx.getSQLState().startsWith("08"))
            {
                return SIN_CONEXION;
            }
        }
        return "Ocurrió un error inesperado. Intente de nuevo.";
    }
}