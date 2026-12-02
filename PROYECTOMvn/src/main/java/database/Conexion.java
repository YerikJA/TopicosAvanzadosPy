package database;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public class Conexion
{

    private static final Properties CONFIG = new Properties();

    static
    {
        try (java.io.InputStream in = Conexion.class.getClassLoader()
                .getResourceAsStream("config.properties"))
        {
            if (in == null)
            {
                throw new RuntimeException("No se encontró config.properties en src/main/resources");
            }
            CONFIG.load(in);
        } catch (IOException e)
        {
            throw new RuntimeException("Error al leer config.properties", e);
        }
    }

    /**
     * Abre una conexión nueva con los datos de config.properties. Si Aiven no
     * responde en 10 segundos, se rinde (para no dejar al usuario esperando
     * sin fin; ver también connectTimeout en la URL).
     */
    public static Connection obtenerConexion() throws SQLException
    {
        DriverManager.setLoginTimeout(10);
        return DriverManager.getConnection(
                CONFIG.getProperty("db.url"),
                CONFIG.getProperty("db.usuario"),
                CONFIG.getProperty("db.clave")
        );
    }
}
