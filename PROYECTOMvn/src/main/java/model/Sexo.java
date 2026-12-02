package model;

import java.util.Objects;

/**
 * Elemento del catálogo CAT_SEXOS. Es aparte de ItemCatalogo porque su clave
 * es una letra ('H', 'M') y no un número.
 */
public class Sexo
{

    private final String id;
    private final String nombre;

    public Sexo(String id, String nombre)
    {
        this.id = id;
        this.nombre = nombre;
    }

    public String getId()
    {
        return id;
    }

    public String getNombre()
    {
        return nombre;
    }

    @Override
    public String toString()
    {
        return nombre;
    }

    @Override
    public boolean equals(Object o)
    {
        if (this == o)
        {
            return true;
        }
        if (!(o instanceof Sexo))
        {
            return false;
        }
        return Objects.equals(id, ((Sexo) o).id);
    }

    @Override
    public int hashCode()
    {
        return Objects.hashCode(id);
    }
}
