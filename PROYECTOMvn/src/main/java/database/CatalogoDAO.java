package database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import exception.*;
import model.ItemCatalogo;
import model.Sexo;

/**
 * Catálogos que llenan los combos y casillas (carreras, materias y sexos).
 * Solo trae los activos ('AC').
 *
 * @author PC
 */
public class CatalogoDAO
{

    private static final Logger log = LoggerFactory.getLogger(CatalogoDAO.class);

    public List<ItemCatalogo> obtenerCarreras() throws AppException
    {
        List<ItemCatalogo> carreras = new ArrayList<>();
        String sql = "SELECT ID_CARRERA, CARRERA FROM CAT_CARRERAS "
                + "WHERE ID_ESTATUS = 'AC' ORDER BY CARRERA";
        log.debug("obtenerCarreras corre en el hilo: {}", Thread.currentThread().getName());
        try (Connection con = Conexion.obtenerConexion(); PreparedStatement ps = con.prepareStatement(sql); ResultSet rs = ps.executeQuery())
        {
            while (rs.next())
            {
                carreras.add(new ItemCatalogo(rs.getInt("ID_CARRERA"),
                        rs.getString("CARRERA")));
            }

        } catch (SQLException e)
        {
            throw new AppException(MensajesError.traducir(e), e);
        }

        return carreras;
    }

    public List<ItemCatalogo> obtenerMaterias() throws AppException
    {
        List<ItemCatalogo> materias = new ArrayList<>();
        String sql = "SELECT ID_MATERIA, MATERIA FROM CAT_MATERIAS "
                + "WHERE ID_ESTATUS = 'AC' ORDER BY MATERIA";
        try (Connection con = Conexion.obtenerConexion(); PreparedStatement ps = con.prepareStatement(sql); ResultSet rs = ps.executeQuery())
        {
            while (rs.next())
            {
                materias.add(new ItemCatalogo(rs.getInt("ID_MATERIA"),
                        rs.getString("MATERIA")));
            }

        } catch (SQLException e)
        {
            throw new AppException(MensajesError.traducir(e), e);
        }

        return materias;
    }

    /** CAT_SEXOS no tiene estatus: se traen todos. */
    public List<Sexo> obtenerSexos() throws AppException
    {
        List<Sexo> sexos = new ArrayList<>();
        String sql = "SELECT ID_SEXO, SEXO FROM CAT_SEXOS ORDER BY SEXO";
        try (Connection con = Conexion.obtenerConexion(); PreparedStatement ps = con.prepareStatement(sql); ResultSet rs = ps.executeQuery())
        {
            while (rs.next())
            {
                sexos.add(new Sexo(rs.getString("ID_SEXO").trim(), rs.getString("SEXO")));
            }
        } catch (SQLException e)
        {
            throw new AppException(MensajesError.traducir(e), e);
        }
        return sexos;
    }

}
