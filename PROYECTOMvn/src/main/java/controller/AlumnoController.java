package controller;

import database.AlumnoDAO;
import exception.AppException;
import java.util.List;
import model.Alumno;
import model.AlumnoResumen;
import model.ItemCatalogo;

/**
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

    
    public String getFaltaEnBase()
    {
        return alumnoDAO.getFaltaEnBase();
    }


    public List<AlumnoResumen> consultarAlumno(int idCarrera) throws AppException
    {
        return alumnoDAO.consultarPorCarrera(idCarrera);
    }


    public List<ItemCatalogo> consultarMaterias(String noControl) throws AppException
    {
        return alumnoDAO.consultarMaterias(noControl);
    }

    /* false si el alumno ya no existe */
    public boolean actualizarAlumno(Alumno alumnoActualizado) throws AppException
    {
        return alumnoDAO.actualizar(alumnoActualizado);
    }

    /* false si el alumno ya no existe */
    public boolean darBajaAlumno(Alumno alumnoBaja) throws AppException
    {
        return alumnoDAO.darBaja(alumnoBaja.getNo_control());
    }
}
