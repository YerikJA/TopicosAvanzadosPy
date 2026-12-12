package database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public class Conexion {
    private static final String URL ="jdbc:oracle:thin:@//localhost:1522/orcl19c";
    private static final String USUARIO ="TP_U3_AD";
    private static final String CLAVE ="TP_4D";
    
    public static Connection obtenerConexion() throws SQLException{
      return DriverManager.getConnection(URL, USUARIO, CLAVE);
    }   
    
}
