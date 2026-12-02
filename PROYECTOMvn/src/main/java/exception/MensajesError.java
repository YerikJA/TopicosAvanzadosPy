package exception;

import java.sql.SQLException;

/**
 * Convierte los errores de MySQL en mensajes que entiende cualquier persona.
 * El usuario nunca ve "Duplicate entry ... for key UQ_EST_CORREO": ve "Ese
 * correo ya está registrado".
 */
public class MensajesError
{

    public static final String SIN_CONEXION = "No hay conexión con la base de datos en Aiven. "
            + "Revisa tu internet y que el servicio de Aiven esté encendido (Running).";

    /** Las vistas buscan esta frase para mostrar "FALTA ACTUALIZAR LA BASE DE DATOS". */
    public static final String ACTUALIZAR_BD = "Ejecuta en Aiven el archivo sql/Complemento_BD_existente.sql "
            + "(agrega lo que falta y NO borra tus alumnos).";

    /** Lo que viene entre las primeras comillas del mensaje, sin el prefijo "tabla." */
    private static String entreComillas(String mensaje)
    {
        if (mensaje == null || mensaje.indexOf('\'') < 0)
        {
            return "";
        }
        int a = mensaje.indexOf('\'');
        int b = mensaje.indexOf('\'', a + 1);
        String nombre = b > a ? mensaje.substring(a + 1, b) : mensaje.substring(a + 1);
        return nombre.substring(nombre.lastIndexOf('.') + 1);
    }

    public static String traducir(Exception e)
    {
        if (e instanceof SQLException)
        {
            SQLException sqlEx = (SQLException) e;
            String detalle = sqlEx.getMessage() == null ? "" : sqlEx.getMessage().toUpperCase();

            switch (sqlEx.getErrorCode())
            {
                case 1045:  // Access denied: usuario o contraseña
                    return "El usuario o la contraseña de la base de datos son incorrectos "
                            + "(revisa config.properties).";

                case 1044:  // sin permiso sobre la base
                case 1049:  // la base no existe
                    return "La base de datos de config.properties no existe o no hay permiso para usarla.";

                case 1062:  // dato repetido (UNIQUE / PRIMARY KEY)
                    if (detalle.contains("UQ_EST_CORREO"))
                    {
                        return "Ese correo ya está registrado con otro alumno. Escribe uno diferente.";
                    }
                    if (detalle.contains("ESTUDIANTE_MATERIA"))
                    {
                        return "Una materia está repetida en la lista del alumno.";
                    }
                    if (detalle.contains("ESTUDIANTES.PRIMARY") || detalle.contains("PK_ESTUDIANTES"))
                    {
                        return "El número de control ya se encuentra registrado.";
                    }
                    return "Ya existe un registro con los datos ingresados.";

                case 3819:  // no cumple un CHECK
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
                    return "Uno de los datos ingresados no cumple con los valores permitidos.";

                case 1048:  // columna NOT NULL con valor nulo
                    return "Falta un dato obligatorio.";

                case 1364:  // "Field 'X' doesn't have a default value": la tabla pide algo que la ventana no captura
                    return "La tabla pide el dato " + entreComillas(sqlEx.getMessage())
                            + ", que el programa no captura. " + ACTUALIZAR_BD;

                case 1452:  // la carrera/materia/sexo ya no existe (llave foránea)
                    return "Una carrera o materia elegida ya no existe en el catálogo. "
                            + "Cierra y vuelve a abrir la ventana.";

                case 1406:  // texto demasiado largo
                    return "Uno de los textos es demasiado largo.";

                case 1264:  // número fuera de rango
                    return "Un número está fuera del rango permitido.";

                case 1146:  // tabla o vista no existe: "Table 'defaultdb.X' doesn't exist"
                    return "A la base de datos le falta la tabla " + entreComillas(sqlEx.getMessage())
                            + ". " + ACTUALIZAR_BD;

                case 1054:  // columna no existe: "Unknown column 'E.X' in 'field list'"
                    return "A la base de datos le falta la columna " + entreComillas(sqlEx.getMessage())
                            + ". " + ACTUALIZAR_BD;

                case 1040:  // demasiadas conexiones
                    return "La base de datos está ocupada (demasiadas conexiones). Intenta en unos segundos.";
            }

            if (detalle.contains("NO SUITABLE DRIVER"))
            {
                return "Falta el driver de MySQL. Haz Clean and Build para que Maven lo descargue.";
            }
            if (sqlEx.getSQLState() != null && sqlEx.getSQLState().startsWith("08"))
            {
                return SIN_CONEXION; // 08xxx = no se pudo conectar / se cortó la conexión
            }
        }
        return "Ocurrió un error inesperado. Intente de nuevo.";
    }
}
