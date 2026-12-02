package views;

import controller.AlumnoController;
import estilos.Estilos;
import exception.AppException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.beans.PropertyChangeListener;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import model.Alumno;
import model.ItemCatalogo;
import model.Sexo;
import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * EDICIÓN de un alumno DENTRO de la ventana principal (ya no es ventana
 * emergente). Ocupa el lugar de la tabla y, mientras tanto, la ficha de la
 * derecha sigue mostrando cómo está guardado el alumno, para comparar.
 *
 * Cómo ayuda al usuario:
 * - Todos los datos en una sola pantalla, en 3 secciones (datos personales,
 * domicilio, datos académicos), con accesos rápidos arriba para saltar a
 * cada una.
 * - Cada campo que cambia se marca en ámbar con lo que tenía antes
 * ("· CAMBIÓ (ANTES: 8.5)"), y abajo se resume qué cambió.
 * - El No. de control no se puede cambiar (es la llave de la tabla).
 * - Si algo está mal, se marca en rojo y la pantalla se desplaza hasta ahí.
 * - Guardar corre en OTRO HILO (SwingWorker): la ventana no se congela.
 *
 * Al terminar avisa a VtnAdministrador con alTerminar(alumnoGuardado), o
 * alTerminar(null) si se canceló. Enter = Guardar, Esc = Cancelar.
 */
public class PnlEdicion extends JPanel implements FormularioIncrustado
{

    private static final Logger log = LoggerFactory.getLogger(PnlEdicion.class);

    private final AlumnoController controller;
    private final Alumno original;
    private final Consumer<Alumno> alTerminar;
    private final FormAlumno form;
    private boolean guardando = false;

    private final JPanel cuerpo = new JPanel(new GridBagLayout());
    private final JScrollPane scroll;
    private final JLabel lblResumen = new JLabel(" ");
    private final JButton btnRestablecer = new JButton("Deshacer cambios");
    private final JButton btnCancelar = new JButton("Cancelar");
    private final JButton btnGuardar = new JButton("Guardar cambios");

    /** Al moverse con Tab, la pantalla se desplaza para que el campo se vea. */
    private final PropertyChangeListener seguirFoco = e ->
    {
        if (e.getNewValue() instanceof JComponent c && SwingUtilities.isDescendingFrom(c, cuerpo))
        {
            mostrarEnPantalla(c);
        }
    };

    public PnlEdicion(AlumnoController controller, List<ItemCatalogo> carreras,
            List<ItemCatalogo> materias, List<Sexo> sexos, Alumno original, Consumer<Alumno> alTerminar)
    {
        super(new BorderLayout());
        this.controller = controller;
        this.original = original;
        this.alTerminar = alTerminar;
        this.form = new FormAlumno(carreras, materias, sexos);

        construir();
        scroll = (JScrollPane) ((BorderLayout) getLayout()).getLayoutComponent(BorderLayout.CENTER);
        form.llenar(original);
        form.alCambiar(this::actualizarResumen);
        actualizarResumen();
    }

    @Override
    public void enfocar()
    {
        SwingUtilities.invokeLater(form.txtNombre::requestFocusInWindow);
    }

    @Override
    public void addNotify()
    {
        super.addNotify();
        if (SwingUtilities.getRootPane(this) != null)
        {
            SwingUtilities.getRootPane(this).setDefaultButton(btnGuardar); // Enter = Guardar
        }
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addPropertyChangeListener("focusOwner", seguirFoco);
    }

    @Override
    public void removeNotify()
    {
        KeyboardFocusManager.getCurrentKeyboardFocusManager().removePropertyChangeListener("focusOwner", seguirFoco);
        if (SwingUtilities.getRootPane(this) != null
                && SwingUtilities.getRootPane(this).getDefaultButton() == btnGuardar)
        {
            SwingUtilities.getRootPane(this).setDefaultButton(null);
        }
        super.removeNotify();
    }

    // ==================================================================
    // INTERFAZ
    // ==================================================================
    private void construir()
    {
        setBackground(Estilos.CREMA_CLARO);

        // ---- encabezado: a quién se edita + accesos a cada sección ----
        JLabel titulo = new JLabel("EDITANDO A " + original.getNombre());
        titulo.setFont(Estilos.fuente(Font.PLAIN, 28));
        titulo.setForeground(Estilos.AZUL);
        JLabel sub = new JLabel("No. de control " + original.getNo_control()
                + "  ·  este número no se puede cambiar");
        sub.setFont(VtnAdministrador.TEXTO.deriveFont(14f));
        sub.setForeground(Estilos.GRIS_TEXTO.darker());
        Estilos.icono(sub, FontAwesomeSolid.LOCK, 13);
        sub.setIconTextGap(8);

        JPanel saltos = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        saltos.setOpaque(false);
        JLabel ir = new JLabel("Ir a:");
        ir.setFont(VtnAdministrador.TEXTO.deriveFont(14f));
        ir.setForeground(Estilos.GRIS_TEXTO.darker());
        saltos.add(ir);

        JPanel textos = new JPanel(new BorderLayout(0, 2));
        textos.setOpaque(false);
        textos.add(titulo, BorderLayout.NORTH);
        textos.add(sub, BorderLayout.CENTER);
        JPanel encabezado = new JPanel(new BorderLayout(0, 10));
        encabezado.setOpaque(false);
        encabezado.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, Estilos.NEGRO),
                BorderFactory.createEmptyBorder(12, 22, 10, 22)));
        encabezado.add(textos, BorderLayout.NORTH);
        encabezado.add(saltos, BorderLayout.SOUTH);
        add(encabezado, BorderLayout.NORTH);

        // ---- cuerpo: las 3 secciones, una debajo de otra ----
        cuerpo.setOpaque(false);
        cuerpo.setBorder(BorderFactory.createEmptyBorder(12, 22, 12, 22));
        int fila = 0;

        JLabel ayuda = new JLabel("<html>Cambia solo lo que necesites. Lo que modifiques se marca en "
                + "<font color='#C27C0E'><b>ámbar</b></font> con lo que tenía antes, y a la derecha ves "
                + "cómo está guardado ahora.</html>");
        ayuda.setFont(VtnAdministrador.TEXTO.deriveFont(14f));
        ayuda.setForeground(Estilos.AZUL_OSCURO);
        Estilos.icono(ayuda, FontAwesomeSolid.INFO_CIRCLE, 15);
        ayuda.setIconTextGap(8);
        GridBagConstraints ga = new GridBagConstraints();
        ga.gridx = 0;
        ga.gridy = fila++;
        ga.gridwidth = 2;
        ga.weightx = 1;
        ga.fill = GridBagConstraints.HORIZONTAL;
        ga.insets = new Insets(0, 0, 12, 0);
        cuerpo.add(ayuda, ga);

        JLabel s1 = seccion(fila++, FontAwesomeSolid.ID_CARD, "Datos personales");
        fila(fila++, form.celda("Nombre(s)", form.txtNombre, FormAlumno.PERSONALES),
                form.celda("Fecha de nacimiento", form.dcNacimiento, FormAlumno.PERSONALES));
        fila(fila++, form.celda("Apellido paterno", form.txtApPat, FormAlumno.PERSONALES),
                form.celda("Apellido materno (opcional)", form.txtApMat, FormAlumno.PERSONALES));
        fila(fila++, form.celda("Sexo", form.cmbSexo, FormAlumno.PERSONALES),
                form.celda("Correo electrónico", form.txtCorreo, FormAlumno.PERSONALES));

        JLabel s2 = seccion(fila++, FontAwesomeSolid.HOME, "Domicilio");
        fila(fila++, form.celda("Calle y número", form.txtCalle, FormAlumno.DOMICILIO),
                form.celda("Código postal", form.txtCp, FormAlumno.DOMICILIO));

        JLabel s3 = seccion(fila++, FontAwesomeSolid.GRADUATION_CAP, "Datos académicos");
        fila(fila++, form.celda("Carrera", form.cmbCarrera, FormAlumno.ACADEMICOS), null);
        fila(fila++, form.celda("Semestre", form.cmbSemestre, FormAlumno.ACADEMICOS),
                form.celda("Promedio (0 a 10)", form.txtPromedio, FormAlumno.ACADEMICOS));
        fila(fila++, form.celda("Materias que cursa (marca una o más)", form.spMaterias, FormAlumno.ACADEMICOS), null);

        GridBagConstraints gr = new GridBagConstraints();
        gr.gridy = fila;
        gr.weighty = 1;
        cuerpo.add(javax.swing.Box.createVerticalGlue(), gr);

        // accesos rápidos del encabezado: llevan a cada sección
        saltos.add(salto("Datos personales", FontAwesomeSolid.ID_CARD, s1, form.txtNombre));
        saltos.add(salto("Domicilio", FontAwesomeSolid.HOME, s2, form.txtCalle));
        saltos.add(salto("Datos académicos", FontAwesomeSolid.GRADUATION_CAP, s3, form.cmbCarrera));

        PanelAjustable ajustable = new PanelAjustable(new BorderLayout());
        ajustable.setOpaque(false);
        ajustable.add(cuerpo, BorderLayout.CENTER);
        JScrollPane sp = new JScrollPane(ajustable);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        add(sp, BorderLayout.CENTER);

        // ---- pie: resumen de cambios + botones (siempre a la vista) ----
        JPanel pie = new JPanel(new BorderLayout(12, 0));
        pie.setBackground(Estilos.CREMA);
        pie.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(2, 0, 0, 0, Estilos.NEGRO),
                BorderFactory.createEmptyBorder(10, 16, 10, 16)));
        lblResumen.setFont(VtnAdministrador.TEXTO);
        lblResumen.setForeground(Estilos.AZUL_OSCURO);
        pie.add(lblResumen, BorderLayout.CENTER);

        boton(btnRestablecer, false, FontAwesomeSolid.UNDO, "Volver a los datos como están guardados");
        boton(btnCancelar, false, FontAwesomeSolid.TIMES, "Salir sin guardar (Esc)");
        boton(btnGuardar, true, FontAwesomeSolid.SAVE, "Guardar los cambios (Enter)");
        btnRestablecer.addActionListener(e ->
        {
            form.llenar(original);
            actualizarResumen();
            enfocar();
        });
        btnCancelar.addActionListener(e -> pedirCerrar());
        btnGuardar.addActionListener(e -> guardar());

        JPanel botones = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        botones.setOpaque(false);
        botones.add(btnRestablecer);
        botones.add(btnCancelar);
        botones.add(btnGuardar);
        pie.add(botones, BorderLayout.EAST);
        add(pie, BorderLayout.SOUTH);

        // Esc cancela mientras el cursor esté dentro del panel
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelar");
        getActionMap().put("cancelar", VtnAdministrador.accion(this::pedirCerrar));
    }

    private JLabel seccion(int fila, Ikon icono, String texto)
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
        g.insets = new Insets(fila <= 1 ? 0 : 14, 0, 10, 0);
        cuerpo.add(l, g);
        return l;
    }

    private void fila(int fila, JComponent izq, JComponent der)
    {
        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.NORTHWEST;
        g.weightx = 1;
        g.gridx = 0;
        g.gridy = fila;
        g.gridwidth = der == null ? 2 : 1;
        g.insets = new Insets(0, 0, 4, der == null ? 0 : 8);
        cuerpo.add(izq, g);
        if (der != null)
        {
            g.gridx = 1;
            g.insets = new Insets(0, 8, 4, 0);
            cuerpo.add(der, g);
        }
    }

    /** Enlace del encabezado que lleva a una sección y pone el cursor en su primer campo. */
    private JButton salto(String texto, Ikon icono, JComponent seccion, JComponent primerCampo)
    {
        JButton b = new JButton(texto);
        b.setFont(VtnAdministrador.TEXTO.deriveFont(Font.BOLD, 14f));
        b.setForeground(Estilos.AZUL);
        b.setContentAreaFilled(false);
        b.setFocusPainted(false);
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        b.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Estilos.AZUL_SUAVE, 1),
                BorderFactory.createEmptyBorder(3, 10, 3, 10)));
        Estilos.icono(b, icono, 13);
        b.setToolTipText("Ir a la sección " + texto);
        b.addActionListener(e ->
        {
            Rectangle r = SwingUtilities.convertRectangle(seccion.getParent(), seccion.getBounds(), cuerpo);
            r.height = scroll.getViewport().getHeight(); // la sección queda arriba
            cuerpo.scrollRectToVisible(r);
            primerCampo.requestFocusInWindow();
        });
        return b;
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
        b.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Estilos.NEGRO, 2), BorderFactory.createEmptyBorder(6, 14, 6, 14)));
    }

    /** Desplaza la pantalla para que se vea la celda completa del campo (título + error). */
    private void mostrarEnPantalla(Component c)
    {
        Component celda = c;
        while (celda.getParent() != null && celda.getParent() != cuerpo)
        {
            celda = celda.getParent();
        }
        if (celda.getParent() == cuerpo)
        {
            Rectangle r = celda.getBounds();
            r.grow(0, 16); // un poco de aire arriba (título) y abajo (mensaje de error)
            cuerpo.scrollRectToVisible(r);
        }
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
                ? "Sin cambios todavía. Modifica lo que necesites y pulsa «Guardar cambios»."
                : "<html><font color='#C27C0E'><b>" + c.size() + (c.size() == 1 ? " cambio" : " cambios")
                + " sin guardar:</b></font> " + String.join(", ", c) + "</html>");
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
        // las 3 secciones; el cursor (y la pantalla) quedan en el primer dato con error
        boolean ok = true;
        for (int p = FormAlumno.ACADEMICOS; p >= FormAlumno.PERSONALES; p--)
        {
            ok &= form.validar(p); // de abajo hacia arriba: el foco termina en el error más arriba
        }
        if (!ok)
        {
            lblResumen.setText("<html><font color='#B42318'><b>Hay datos por corregir</b></font> "
                    + "(en rojo).</html>");
            JComponent conError = form.primerConError();
            if (conError != null)
            {
                // se desplaza hasta el dato con error para que se vea su mensaje completo
                SwingUtilities.invokeLater(() -> mostrarEnPantalla(conError));
            }
            return;
        }

        Alumno editado = form.leer(original.getNo_control());
        editado.setEstatus(original.getEstatus());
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
                        alTerminar.accept(editado);
                    } else
                    {
                        JOptionPane.showMessageDialog(PnlEdicion.this,
                                "Este alumno ya no existe o alguien más lo dio de baja.\n"
                                + "Pulsa «Cancelar» para volver a la lista actualizada.",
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
                        lblResumen.setText("<html><font color='#B42318'><b>No se guardó:</b></font> " + msg + "</html>");
                    } else
                    {
                        JOptionPane.showMessageDialog(PnlEdicion.this, msg, "No se pudo guardar",
                                JOptionPane.ERROR_MESSAGE);
                    }
                }
            }
        };
        worker.execute();
    }

    /** Mientras se guarda: campos y botones bloqueados un momento, cursor de espera. */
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

    @Override
    public boolean pedirCerrar()
    {
        if (guardando)
        {
            JOptionPane.showMessageDialog(this, "Espera un momento: se están guardando los cambios.",
                    "Guardando", JOptionPane.INFORMATION_MESSAGE);
            return false;
        }
        List<String> c = form.cambios(original);
        if (!c.isEmpty())
        {
            Object[] opciones =
            {
                "Sí, descartar cambios", "No, seguir editando"
            };
            int r = JOptionPane.showOptionDialog(this, "Hiciste " + c.size()
                    + (c.size() == 1 ? " cambio" : " cambios") + " que todavía no se guardan ("
                    + String.join(", ", c) + ").\n¿Quieres salir y perderlos?",
                    "Salir sin guardar", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE,
                    null, opciones, opciones[1]);
            if (r != 0)
            {
                return false;
            }
        }
        alTerminar.accept(null);
        return true;
    }

    /** Panel que se ajusta al ancho visible: solo se desplaza hacia abajo. */
    private static class PanelAjustable extends JPanel implements javax.swing.Scrollable
    {

        PanelAjustable(java.awt.LayoutManager layout)
        {
            super(layout);
        }

        @Override
        public java.awt.Dimension getPreferredScrollableViewportSize()
        {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(Rectangle r, int orientacion, int dir)
        {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(Rectangle r, int orientacion, int dir)
        {
            return r.height;
        }

        @Override
        public boolean getScrollableTracksViewportWidth()
        {
            return true;
        }

        @Override
        public boolean getScrollableTracksViewportHeight()
        {
            return getParent() != null && getParent().getHeight() > getPreferredSize().height;
        }
    }
}
