
package database;

import java.sql.Connection;
import java.sql.SQLException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class PruebaConexion {
   private static final Logger log = LoggerFactory.getLogger(PruebaConexion.class);
   
    public static void main(String[] args) {
        try (Connection con = Conexion.obtenerConexion()) {
            System.out.println(con.isValid(2));
        } catch (Exception e) {
            log.error("Error al conectar", e);
        }
    }
}
