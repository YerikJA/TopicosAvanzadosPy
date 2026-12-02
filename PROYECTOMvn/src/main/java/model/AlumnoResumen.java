package model;

/**
 * Datos cortos de un alumno para la consulta por carrera (guía B1-A).
 *
 * @author yerik
 */
public class AlumnoResumen
{

    private final String no_control;
    private final String nombre;
    private final String correo;
    private final String carrera;

    public AlumnoResumen(String no_control, String nombre, String correo, String carrera)
    {
        this.no_control = no_control;
        this.nombre = nombre;
        this.correo = correo;
        this.carrera = carrera;
    }

    public String getNo_control()
    {
        return no_control;
    }

    public String getNombre()
    {
        return nombre;
    }

    public String getCorreo()
    {
        return correo;
    }

    public String getCarrera()
    {
        return carrera;
    }
}
