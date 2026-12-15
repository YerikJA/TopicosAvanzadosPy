package validaciones;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;

public class ValidadorAlumno
{

    private static final Pattern NOMBRE
            = Pattern.compile("^\\p{L}+(\\s\\p{L}+)*$");

    private static final Pattern CORREO
            = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");

    private static final Pattern NUMERICOS
            = Pattern.compile("^\\d+$");

    private static final Pattern CODIGO_POSTAL
            = Pattern.compile("^\\d{5}$");

    private static final Pattern PROMEDIO
            = Pattern.compile("^\\d{1,2}([.,]\\d{1,2})?$");

    public static final double PROMEDIO_MAXIMO = 10;
    public static final int EDAD_MINIMA = 15;

    public static boolean esVacio(String texto)
    {
        return texto == null || texto.trim().isEmpty();
    }

    public static boolean validarNumericos(String numericos)
    {
        return numericos != null && NUMERICOS.matcher(numericos.trim()).matches();

    }

    public static boolean nombreValido(String nombre)
    {
        return nombre != null && NOMBRE.matcher(nombre.trim()).matches();
    }

    public static boolean largoValido(String texto, int maximo)
    {
        return texto == null || texto.trim().length() <= maximo;
    }

    public static boolean correoValido(String correo)
    {
        return correo != null && CORREO.matcher(correo.trim()).matches();
    }

    public static boolean codigoPostalValido(String cp)
    {
        return cp != null && CODIGO_POSTAL.matcher(cp.trim()).matches();
    }

    public static boolean calleConNumero(String calle)
    {
        if (esVacio(calle))
        {
            return false;
        }
        String c = calle.toUpperCase();
        return c.matches(".*\\d.*") || c.contains("S/N") || c.contains("SN ") || c.endsWith(" SN");
    }

    public static boolean semestreValido(int semestre)
    {
        return semestre >= 1 && semestre <= 12;
    }

    public static Double promedioValido(String promedio)
    {
        if (esVacio(promedio) || !PROMEDIO.matcher(promedio.trim()).matches())
        {
            return null;
        }
        double dpromedio = Double.parseDouble(promedio.trim().replace(',', '.'));
        if (dpromedio >= 0 && dpromedio <= PROMEDIO_MAXIMO)
        {
            return dpromedio;
        }
        return null;
    }

    public static boolean seleccionCb(int ind)
    {
        return ind <= 0;
    }

    public static boolean materiasVacias(List<?> materias)
    {
        return materias == null || materias.isEmpty();
    }

    public static boolean fechaVacia(Date fechaNacimiento)
    {
        return fechaNacimiento == null;
    }

    public static boolean fechaFutura(Date fechaNacimiento)
    {
        if (fechaNacimiento != null)
        {
            return fechaNacimiento.after(new Date());
        }
        return false;
    }

    public static boolean fechaPasada(Date fechaNacimiento)
    {
        if (fechaNacimiento != null)
        {
            Date limite = Date.from(LocalDate.of(1950, 1, 1)
                    .atStartOfDay(ZoneId.systemDefault()).toInstant());
            return fechaNacimiento.before(limite);
        }
        return false;
    }

    public static boolean muyJoven(Date fechaNacimiento)
    {
        if (fechaNacimiento != null)
        {
            Date limite = Date.from(LocalDate.now().minusYears(EDAD_MINIMA)
                    .atStartOfDay(ZoneId.systemDefault()).toInstant());
            return fechaNacimiento.after(limite);
        }
        return false;
    }

}
