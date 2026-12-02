package views;

import controller.AlumnoController;
import estilos.Estilos;
import exception.AppException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.WindowConstants;
import model.Alumno;
import model.ItemCatalogo;
import model.Sexo;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * EDICIÓN de un alumno en una ventanita (modal), con todos los datos a la
 * vista en 3 secciones: datos personales, domicilio y datos académicos.
 *
 * - El No. de control no se puede cambiar (es la llave de la tabla).
 * - Cada campo que cambia se marca en ámbar ("· MODIFICADO") y abajo se
 * resume qué cambió. Si se pulsa "Guardar cambios" sin cambiar nada, se
 * explica en vez de tener el botón apagado.
 * - Guardar se hace en OTRO HILO (SwingWorker) para no congelar la ventana.
 *
 * Enter = guardar, Esc = cancelar.
 */
public class DlgAlumno extends JDialog
{

    private static final Logger log = LoggerFactory.getLogger(DlgAlumno.class);

    private final AlumnoController controller;
    private final Alumno original;
    private final FormAlumno form;
    private Alumno resultado;        // alumno guardado (null si se canceló)
    private boolean guardando = false;

    private final JLabel lblResumen = new JLabel(" ");
    private final JButton btnRestablecer = new JButton("Deshacer cambios");
    private final JButton btnCancelar = new JButton("Cancelar");
    private final JButton btnGuardar = new JButton("Guardar cambios");

    public DlgAlumno(JFrame duenio, AlumnoController controller, List<ItemCatalogo> carreras,
            List<ItemCatalogo> materias, List<Sexo> sexos, Alumno original)
    {
        super(duenio, "Editar alumno · No. de control " + original.getNo_control(), true);
        this.controller = controller;
        this.original = original;
        this.form = new FormAlumno(carreras, materias, sexos);

        construir();
        form.llenar(original);
        form.alCambiar(this::actualizarResumen);
        actualizarResumen();

        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        addWindowListener(new java.awt.event.WindowAdapter()
        {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e)
            {
                cancelar(); // la X pregunta igual que el botón Cancelar
            }
        });

        pack();
        Dimension pantalla = java.awt.Toolkit.getDefaultToolkit().getScreenSize();
        setSize(Math.max(getWidth(), 880), Math.min(getHeight(), pantalla.height - 80));
        setMinimumSize(new Dimension(760, 520));
        setLocationRelativeTo(duenio);
        SwingUtilities.invokeLater(form.txtNombre::requestFocusInWindow);
    }

    /** Alumno guardado, o null si el usuario canceló. */
    public Alumno getResultado()
    {
        return resultado;
    }

    // ==================================================================
    // INTERFAZ
    // ==================================================================
    private void construir()
    {
        JPanel raiz = new JPanel(new BorderLayout());
        raiz.setBackground(Estilos.CREMA_CLARO);
        setContentPane(raiz);

        // ---- encabezado ----
        JLabel titulo = new JLabel("EDITAR ALUMNO");
        titulo.setFont(Estilos.fuente(Font.PLAIN, 30));
        titulo.setForeground(Estilos.AZUL);
        JLabel sub = new JLabel("No. de control " + original.getNo_control()
                + "  ·  este número no se puede cambiar");
        sub.setFont(VtnAdministrador.TEXTO.deriveFont(14f));
        sub.setForeground(Estilos.GRIS_TEXTO.darker());
        Estilos.icono(sub, FontAwesomeSolid.LOCK, 13);
        sub.setIconTextGap(8);
        JPanel encabezado = new JPanel(new BorderLayout(0, 4));
        encabezado.setBackground(Estilos.CREMA_CLARO);
        encabezado.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, Estilos.NEGRO),
                BorderFactory.createEmptyBorder(14, 26, 12, 26)));
        encabezado.add(titulo, BorderLayout.NORTH);
        encabezado.add(sub, BorderLayout.CENTER);
        raiz.add(encabezado, BorderLayout.NORTH);

        // ---- formulario en 3 secciones ----
        JPanel f = new JPanel(new GridBagLayout());
        f.setOpaque(false);
        f.setBorder(BorderFactory.createEmptyBorder(16, 26, 10, 26));
        int fila = 0;

        seccion(f, fila++, FontAwesomeSolid.ID_CARD, "Datos personales");
        fila(f, fila++, form.celda("Nombre(s)", form.txtNombre, FormAlumno.PERSONALES),
                form.celda("Fecha de nacimiento", form.dcNacimiento, FormAlumno.PERSONALES));
        fila(f, fila++, form.celda("Apellido paterno", form.txtApPat, FormAlumno.PERSONALES),
                form.celda("Apellido materno (opcional)", form.txtApMat, FormAlumno.PERSONALES));
        fila(f, fila++, form.celda("Sexo", form.cmbSexo, FormAlumno.PERSONALES),
                form.celda("Correo electrónico", form.txtCorreo, FormAlumno.PERSONALES));

        seccion(f, fila++, FontAwesomeSolid.HOME, "Domicilio");
        fila(f, fila++, form.celda("Calle y número", form.txtCalle, FormAlumno.DOMICILIO),
                form.celda("Código postal", form.txtCp, FormAlumno.DOMICILIO));

        seccion(f, fila++, FontAwesomeSolid.GRADUATION_CAP, "Datos académicos");
        fila(f, fila++, form.celda("Carrera", form.cmbCarrera, FormAlumno.ACADEMICOS), null);
        fila(f, fila++, form.celda("Semestre", form.cmbSemestre, FormAlumno.ACADEMICOS),
                form.celda("Promedio (0 a 10)", form.txtPromedio, FormAlumno.ACADEMICOS));
        fila(f, fila++, form.celda("Materias que cursa (marca una o más)", form.spMaterias, FormAlumno.ACADEMICOS), null);

        JScrollPane sp = new JScrollPane(f);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.getViewport().setBackground(Estilos.CREMA_CLARO);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        raiz.add(sp, BorderLayout.CENTER);

        // ---- pie: resumen de cambios + botones ----
        JPanel pie = new JPanel(new BorderLayout(12, 0));
        pie.setBackground(Estilos.CREMA);
        pie.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(2, 0, 0, 0, Estilos.NEGRO),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));
        lblResumen.setFont(VtnAdministrador.TEXTO);
        lblResumen.setForeground(Estilos.AZUL_OSCURO);
        pie.add(lblResumen, BorderLayout.CENTER);

        boton(btnRestablecer, false, FontAwesomeSolid.UNDO, "Volver a los datos como estaban");
        boton(btnCancelar, false, FontAwesomeSolid.TIMES, "Cerrar sin guardar (Esc)");
        boton(btnGuardar, true, FontAwesomeSolid.SAVE, "Guardar los cambios (Enter)");
        btnRestablecer.addActionListener(e ->
        {
            form.llenar(original);
            actualizarResumen();
        });
        btnCancelar.addActionListener(e -> cancelar());
        btnGuardar.addActionListener(e -> guardar());

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        botones.setOpaque(false);
        botones.add(btnRestablecer);
        botones.add(btnCancelar);
        botones.add(btnGuardar);
        pie.add(botones, BorderLayout.EAST);
        raiz.add(pie, BorderLayout.SOUTH);

        getRootPane().setDefaultButton(btnGuardar);
        getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelar");
        getRootPane().getActionMap().put("cancelar", VtnAdministrador.accion(this::cancelar));
    }

    private static void seccion(JPanel p, int fila, Ikon icono, String texto)
    {
        JLabel l = new JLabel(texto.toUpperCase());
        Estilos.estilizarBarraSeccion(l);   // barra negra con texto blanco
        l.setForeground(Color.WHITE);
        Estilos.icono(l, icono, 17);
        l.setIconTextGap(10);
        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.gridy = fila;
        g.gridwidth = 2;
        g.weightx = 1;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.insets = new Insets(fila == 0 ? 0 : 12, 0, 10, 0);
        p.add(l, g);
    }

    private static void fila(JPanel p, int fila, JComponent izq, JComponent der)
    {
        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.NORTHWEST;
        g.weightx = 1;
        g.gridx = 0;
        g.gridy = fila;
        g.gridwidth = der == null ? 2 : 1;
        g.insets = new Insets(0, 0, 4, der == null ? 0 : 8);
        p.add(izq, g);
        if (der != null)
        {
            g.gridx = 1;
            g.insets = new Insets(0, 8, 4, 0);
            p.add(der, g);
        }
    }

    private static void boton(JButton b, boolean principal, Ikon icono, String ayuda)
    {
        if (principal)
        {
            Estilos.estilizarBotonPrincipal(b);
        } else
        {
            Estilos.estilizarBoton(b);
        }
        VtnAdministrador.compactar(b, 19);
        Estilos.icono(b, icono, 16);
        b.setToolTipText(ayuda);
    }

    // ==================================================================
    // CAMBIOS
    // ==================================================================
    private void actualizarResumen()
    {
        if (guardando)
        {
            return;
        }
        List<String> c = form.cambios(original);
        lblResumen.setText(c.isEmpty()
                ? "Sin cambios todavía. Modifica lo que necesites y pulsa Guardar cambios."
                : "<html><b>" + c.size() + (c.size() == 1 ? " cambio:" : " cambios:") + "</b> "
                + String.join(", ", c) + "</html>");
        // "Guardar" nunca se apaga (si no hay cambios, lo explica al pulsarlo);
        // "Deshacer cambios" solo aparece cuando hay algo que deshacer
        btnRestablecer.setVisible(!c.isEmpty());
    }

    // ==================================================================
    // GUARDAR (en otro hilo)
    // ==================================================================
    private void guardar()
    {
        if (guardando)
        {
            return;
        }
        if (form.cambios(original).isEmpty())
        {
            JOptionPane.showMessageDialog(this, "Todavía no has cambiado ningún dato.\n"
                    + "Modifica lo que necesites y después pulsa «Guardar cambios».\n"
                    + "Si no quieres cambiar nada, pulsa «Cancelar».",
                    "Sin cambios", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        // las 3 secciones; el cursor queda en el primer dato con error
        boolean ok = true;
        for (int p = FormAlumno.ACADEMICOS; p >= FormAlumno.PERSONALES; p--)
        {
            ok &= form.validar(p); // de abajo hacia arriba: el foco termina en el error más arriba
        }
        if (!ok)
        {
            lblResumen.setText("<html><font color='#B42318'><b>Hay datos por corregir</b></font> "
                    + "(marcados en rojo).</html>");
            return;
        }

        Alumno editado = form.leer(original.getNo_control());
        ocupado(true);

        SwingWorker<Boolean, Void> worker = new SwingWorker<>()
        {
            @Override
            protected Boolean doInBackground() throws AppException
            {
                log.debug("actualizar alumno corre en el hilo: {}", Thread.currentThread().getName());
                return controller.actualizarAlumno(editado);
            }

            @Override
            protected void done()
            {
                ocupado(false);
                try
                {
                    if (get())
                    {
                        log.info("Alumno {} actualizado", editado.getNo_control());
                        resultado = editado;
                        dispose();
                    } else
                    {
                        JOptionPane.showMessageDialog(DlgAlumno.this,
                                "Este alumno ya no existe o alguien más lo dio de baja.\n"
                                + "Cierra esta ventana para ver la lista actualizada.",
                                "No se guardó", JOptionPane.WARNING_MESSAGE);
                    }
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    Throwable causa = e.getCause();
                    String msg = (causa instanceof AppException) ? causa.getMessage()
                            : "Error inesperado al guardar. Intenta de nuevo.";
                    log.error("Error al actualizar alumno", e);
                    if (msg.toLowerCase().contains("correo"))
                    {
                        form.marcarError(form.txtCorreo, msg);
                        form.txtCorreo.requestFocusInWindow();
                    } else
                    {
                        JOptionPane.showMessageDialog(DlgAlumno.this, msg, "No se pudo guardar",
                                JOptionPane.ERROR_MESSAGE);
                    }
                }
            }
        };
        worker.execute();
    }

    private void ocupado(boolean si)
    {
        guardando = si;
        form.setHabilitado(!si);
        btnCancelar.setEnabled(!si);
        btnRestablecer.setEnabled(!si);
        btnGuardar.setEnabled(!si);
        btnGuardar.setText(si ? "Guardando..." : "Guardar cambios");
        if (si)
        {
            lblResumen.setText("Guardando en la base de datos, espera un momento...");
        } else
        {
            actualizarResumen();
        }
        setCursor(si ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : null);
    }

    private void cancelar()
    {
        if (guardando)
        {
            return;
        }
        if (!form.cambios(original).isEmpty())
        {
            Object[] opciones =
            {
                "Sí, descartar", "No, seguir editando"
            };
            int r = JOptionPane.showOptionDialog(this, "Hiciste cambios que todavía no se guardan.\n"
                    + "¿Quieres cerrar y perderlos?",
                    "Salir sin guardar", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE,
                    null, opciones, opciones[1]);
            if (r != 0)
            {
                return;
            }
        }
        resultado = null;
        dispose();
    }
}
