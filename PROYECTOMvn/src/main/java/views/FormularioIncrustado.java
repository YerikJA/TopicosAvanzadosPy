package views;

/**
 * Un formulario que se muestra DENTRO de VtnAdministrador (en el lugar de la
 * tabla), en vez de abrir una ventana emergente. Lo cumplen:
 *
 * - PnlAlumno ..... alta de un alumno (3 pasos)
 * - PnlEdicion .... edición de un alumno (una pantalla con 3 secciones)
 *
 * Así la ventana principal los trata igual: si el usuario pulsa otro botón o
 * un filtro mientras uno está abierto, primero se le pide cerrarlo.
 */
public interface FormularioIncrustado
{

    /**
     * Pide salir del formulario. Si hay datos sin guardar, pregunta antes de
     * perderlos.
     *
     * @return true si se cerró; false si el usuario decidió seguir (o si se
     * está guardando en ese momento).
     */
    boolean pedirCerrar();

    /** Pone el cursor en el campo donde conviene empezar. */
    void enfocar();
}
