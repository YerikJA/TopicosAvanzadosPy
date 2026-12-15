package model;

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

    @Override
    public String toString()
    {
        String c = calle == null ? "" : calle;
        return codigoPostal == null || codigoPostal.isBlank() ? c : c + ", C.P. " + codigoPostal;
    }
}
