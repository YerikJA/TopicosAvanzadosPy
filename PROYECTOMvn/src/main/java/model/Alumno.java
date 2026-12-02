package model;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Un alumno completo, tal como lo guarda la tabla ESTUDIANTES (más su
 * domicilio y sus materias).
 *
 * - El No. de control lo genera MySQL (AUTO_INCREMENT): en un alumno nuevo va en
 * null hasta que se guarda.
 * - El promedio va de 0 a 10, igual que en la tabla.
 * - El apellido materno es opcional (puede ser null).
 */
public class Alumno
{

    private String no_control;
    private final String nombres;
    private final String apellidoPat;
    private final String apellidoMat;
    private final String correo;
    private final Sexo sexo;
    private final ItemCatalogo carerra;
    private final int semestre;
    private final double promedio;
    private final Date fechaNaciomiento;
    private final List<ItemCatalogo> materias;
    private final Domicilio domicilio;
    private String estatus = "ACTIVO"; // texto de CAT_ESTATUS (ACTIVO, EGRESADO...)

    public Alumno(String no_control, String nombres, String apellidoPat, String apellidoMat,
            String correo, Sexo sexo, ItemCatalogo carerra, int semestre, double promedio,
            Date fechaNacimiento, List<ItemCatalogo> materias, Domicilio domicilio)
    {
        this.no_control = no_control;
        this.nombres = nombres;
        this.apellidoPat = apellidoPat;
        this.apellidoMat = apellidoMat;
        this.correo = correo;
        this.sexo = sexo;
        this.carerra = carerra;
        this.semestre = semestre;
        this.promedio = promedio;
        this.fechaNaciomiento = fechaNacimiento;
        this.materias = materias == null ? new ArrayList<>() : materias;
        this.domicilio = domicilio;
    }

    public String getNo_control()
    {
        return no_control;
    }

    /** Lo usa el DAO para poner el No. de control que generó MySQL. */
    public void setNo_control(String no_control)
    {
        this.no_control = no_control;
    }

    /** Nombre completo: "NOMBRE APELLIDO_PAT APELLIDO_MAT" sin espacios de sobra. */
    public String getNombre()
    {
        StringBuilder sb = new StringBuilder();
        for (String parte : new String[]
        {
            nombres, apellidoPat, apellidoMat
        })
        {
            if (parte != null && !parte.isBlank())
            {
                sb.append(sb.length() > 0 ? " " : "").append(parte.trim());
            }
        }
        return sb.toString();
    }

    public String getNombres()
    {
        return nombres;
    }

    public String getApellidoPat()
    {
        return apellidoPat;
    }

    public String getApellidoMat()
    {
        return apellidoMat;
    }

    public String getCorreo()
    {
        return correo;
    }

    public Sexo getSexo()
    {
        return sexo;
    }

    public ItemCatalogo getCarerra()
    {
        return carerra;
    }

    public int getSemestre()
    {
        return semestre;
    }

    public double getPromedio()
    {
        return promedio;
    }

    public Date getFechaNaciomiento()
    {
        return fechaNaciomiento;
    }

    public List<ItemCatalogo> getMaterias()
    {
        return materias;
    }

    public Domicilio getDomicilio()
    {
        return domicilio;
    }

    public String getEstatus()
    {
        return estatus;
    }

    public void setEstatus(String estatus)
    {
        this.estatus = estatus;
    }
}
