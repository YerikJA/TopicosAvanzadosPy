package model;

/**
 * Domicilio del alumno (tabla DOMICILIOS): calle con número y código postal.
 * Municipio y colonia no se guardan porque se deducen del código postal.
 */
public class Domicilio
{

    private final String calle;
    private final String codigoPostal;

    public Domicilio(String calle, String codigoPostal)
    {
        this.calle = calle;
        this.codigoPostal = codigoPostal;
    }

    public String getCalle()
    {
        return calle;
    }

    public String getCodigoPostal()
    {
        return codigoPostal;
    }

    /** "AV. REFORMA 123, C.P. 06000" */
    @Override
    public String toString()
    {
        String c = calle == null ? "" : calle;
        return codigoPostal == null || codigoPostal.isBlank() ? c : c + ", C.P. " + codigoPostal;
    }
}
