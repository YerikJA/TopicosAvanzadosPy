package controller;

import database.AlumnoDAO;
import exception.AppException;
import java.util.List;
import model.Alumno;
import model.AlumnoResumen;
import model.ItemCatalogo;

/**
 * Puente entre las ventanas y la base de datos (patrón MVC): la vista nunca
 * habla directo con el DAO.
 *
 * Todos los métodos van a la base de datos, así que pueden tardar y pueden
 * fallar (AppException). Por eso las ventanas los llaman dentro de un
 * SwingWorker (otro hilo) y muestran e.getMessage() si algo sale mal.
 *
 * @author Luigi
 */
public class AlumnoController
{

    private final AlumnoDAO alumnoDAO = new AlumnoDAO();

    /** Alta. Devuelve el No. de control que generó la base de datos. */
    public String agregarAlumno(Alumno alumno) throws AppException
    {
        return alumnoDAO.insertar(alumno);
    }

    /** Todos los alumnos (sin los dados de baja), con domicilio y materias. */
    public List<Alumno> consultarAlumnos() throws AppException
    {
        return alumnoDAO.consultarAlumnos();
    }

    /**
     * Qué le falta a la base (FECHA_NACIMIENTO / ESTUDIANTE_MATERIA) según la
     * última consulta, o null si está completa.
     */
    public String getFaltaEnBase()
    {
        return alumnoDAO.getFaltaEnBase();
    }

    /** Guía B1-A: resumen de los alumnos de una carrera. */
    public List<AlumnoResumen> consultarAlumno(int idCarrera) throws AppException
    {
        return alumnoDAO.consultarPorCarrera(idCarrera);
    }

    /** Guía B1-B: materias de un alumno. */
    public List<ItemCatalogo> consultarMaterias(String noControl) throws AppException
    {
        return alumnoDAO.consultarMaterias(noControl);
    }

    /** Edición. false si el alumno ya no existe (o ya estaba dado de baja). */
    public boolean actualizarAlumno(Alumno alumnoActualizado) throws AppException
    {
        return alumnoDAO.actualizar(alumnoActualizado);
    }

    /** Baja lógica. false si el alumno ya no existe (o ya estaba dado de baja). */
    public boolean darBajaAlumno(Alumno alumnoBaja) throws AppException
    {
        return alumnoDAO.darBaja(alumnoBaja.getNo_control());
    }
}
