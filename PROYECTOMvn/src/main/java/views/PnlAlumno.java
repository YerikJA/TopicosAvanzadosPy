package views;

import controller.AlumnoController;
import estilos.Estilos;
import exception.AppException;
import java.awt.BorderLayout;
import java.awt.CardLayout;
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
import java.util.function.Consumer;
import java.util.function.IntConsumer;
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
 * ALTA de un alumno en 3 pasos, DENTRO de la ventana principal (no es una
 * ventana emergente):
 *
 * 1) Datos personales: nombre, apellidos, fecha de nacimiento, sexo y correo.
 * 2) Domicilio: calle con número y código postal.
 * 3) Datos académicos: carrera, semestre, promedio y materias.
 *
 * - "Siguiente" solo avanza si el paso está bien; si no, marca en rojo qué
 * corregir y pone el cursor ahí.
 * - El No. de control NO se pide: lo genera la base de datos y se muestra al
 * guardar.
 * - Guardar se hace en OTRO HILO (SwingWorker): la ventana no se congela y el
 * botón dice "Guardando..." mientras tanto.
 *
 * Al guardar avisa a VtnAdministrador con "alTerminar(alumno)" y pregunta qué
 * sigue: volver a la lista (opción por defecto) o registrar otro. Para salir
 * llama "alTerminar(null)". Enter = Siguiente / Guardar, Esc = Cancelar.
 */
public class PnlAlumno extends JPanel implements FormularioIncrustado
{

    private static final Logger log = LoggerFactory.getLogger(PnlAlumno.class);

    private static final String[] NOMBRE_PASO =
    {
        "", "DATOS PERSONALES", "DOMICILIO", "DATOS ACADÉMICOS"
    };
    private static final String[] AYUDA_PASO =
    {
        "",
        "Completa los datos personales y presiona Siguiente",
        "Escribe el domicilio y presiona Siguiente",
        "Elige carrera, semestre y materias, y presiona Guardar alumno"
    };

    private final AlumnoController controller;
    private final Consumer<Alumno> alTerminar; // se llama al guardar (alumno) o cancelar (null)
    private final FormAlumno form;

    private int pasoActual = 1;
    private boolean guardando = false;
    private IntConsumer alCambiarPaso;      // avisa a la ventana en qué paso vamos

    private final JPanel pnlCards = new JPanel(new CardLayout());
    private final JLabel lblTitulo = new JLabel();
    private final IndicadorPasos indicador = new IndicadorPasos();
    private final JLabel lblExito = new JLabel();               // aviso verde después de guardar
    private final JLabel lblResumen = new JLabel(" ");
    private final JButton btnAnterior = new JButton("Anterior");
    private final JButton btnSiguiente = new JButton("Siguiente");
    private final JButton btnCancelar = new JButton("Cancelar");
    private final JButton btnGuardar = new JButton("Guardar alumno");

    public PnlAlumno(AlumnoController controller, List<ItemCatalogo> carreras,
            List<ItemCatalogo> materias, List<Sexo> sexos, Consumer<Alumno> alTerminar)
    {
        super(new BorderLayout());
        this.controller = controller;
        this.alTerminar = alTerminar;
        this.form = new FormAlumno(carreras, materias, sexos);

        construir();
        form.alCambiar(() -> lblExito.setVisible(lblExito.isVisible() && !form.hayDatos()));
        actualizarVistaPasos();
    }

    /** La ventana se entera de en qué paso va el usuario (para su guía). */
    public void setAlCambiarPaso(IntConsumer accion)
    {
        this.alCambiarPaso = accion;
        accion.accept(pasoActual);
    }

    /** Pone el cursor en el primer campo del paso actual. */
    public void enfocar()
    {
        SwingUtilities.invokeLater(() -> primerCampo().requestFocusInWindow());
    }

    private JComponent primerCampo()
    {
        switch (pasoActual)
        {
            case 1:
                return form.txtNombre;
            case 2:
                return form.txtCalle;
            default:
                return form.cmbCarrera;
        }
    }

    private void actualizarBotonPorDefecto()
    {
        if (SwingUtilities.getRootPane(this) != null)
        {
            SwingUtilities.getRootPane(this).setDefaultButton(pasoActual < 3 ? btnSiguiente : btnGuardar);
        }
    }

    @Override
    public void addNotify()
    {
        super.addNotify();
        actualizarBotonPorDefecto();
    }

    @Override
    public void removeNotify()
    {
        if (SwingUtilities.getRootPane(this) != null)
        {
            JButton def = SwingUtilities.getRootPane(this).getDefaultButton();
            if (def == btnGuardar || def == btnSiguiente)
            {
                SwingUtilities.getRootPane(this).setDefaultButton(null);
            }
        }
        super.removeNotify();
    }

    // ==================================================================
    // INTERFAZ
    // ==================================================================
    private void construir()
    {
        setBackground(Estilos.CREMA_CLARO);

        // ---- encabezado: título del paso + indicador ① —— ② —— ③ ----
        lblTitulo.setFont(Estilos.fuente(Font.PLAIN, 28));
        lblTitulo.setForeground(Estilos.AZUL);
        JPanel encabezado = new JPanel(new BorderLayout(0, 6));
        encabezado.setOpaque(false);
        encabezado.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, Estilos.NEGRO),
                BorderFactory.createEmptyBorder(10, 22, 10, 22)));
        encabezado.add(lblTitulo, BorderLayout.NORTH);
        encabezado.add(indicador, BorderLayout.CENTER);
        add(encabezado, BorderLayout.NORTH);

        // ---- aviso verde de "registrado" (en lugar de una ventanita) ----
        lblExito.setOpaque(true);
        lblExito.setBackground(new Color(0xE3F4EA));
        lblExito.setForeground(new Color(0x14532D));
        lblExito.setFont(VtnAdministrador.TEXTO.deriveFont(14f));
        lblExito.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(0x1D7A3A), 2),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        Estilos.icono(lblExito, FontAwesomeSolid.CHECK_CIRCLE, 20);
        lblExito.setIconTextGap(10);
        lblExito.setVisible(false);

        // ==========================================
        // PASO 1: DATOS PERSONALES
        // ==========================================
        JPanel p1 = paso(FontAwesomeSolid.ID_CARD, "Datos personales",
                "Escríbelos como aparecen en el acta de nacimiento del alumno.");
        GridBagConstraints g = restricciones();
        g.gridy = 2;
        g.gridwidth = 2;
        g.insets = new Insets(0, 0, 10, 0);
        p1.add(lblExito, g);
        fila(p1, 3, form.celda("Nombre(s)", form.txtNombre, FormAlumno.PERSONALES), null);
        fila(p1, 4, form.celda("Apellido paterno", form.txtApPat, FormAlumno.PERSONALES),
                form.celda("Apellido materno (opcional)", form.txtApMat, FormAlumno.PERSONALES));
        fila(p1, 5, form.celda("Fecha de nacimiento", form.dcNacimiento, FormAlumno.PERSONALES),
                form.celda("Sexo", form.cmbSexo, FormAlumno.PERSONALES));
        fila(p1, 6, form.celda("Correo electrónico", form.txtCorreo, FormAlumno.PERSONALES), null);
        relleno(p1, 7);

        // ==========================================
        // PASO 2: DOMICILIO
        // ==========================================
        JPanel p2 = paso(FontAwesomeSolid.HOME, "Domicilio",
                "Dónde vive el alumno. La colonia y el municipio se sacan del código postal.");
        fila(p2, 3, form.celda("Calle y número", form.txtCalle, FormAlumno.DOMICILIO), null);
        fila(p2, 4, form.celda("Código postal", form.txtCp, FormAlumno.DOMICILIO), nota(
                "¿No lo sabes? Búscalo en el recibo de luz o agua del alumno."));
        relleno(p2, 5);

        // ==========================================
        // PASO 3: DATOS ACADÉMICOS
        // ==========================================
        JPanel p3 = paso(FontAwesomeSolid.GRADUATION_CAP, "Datos académicos",
                "El No. de control no se escribe: el sistema lo asigna al guardar.");
        fila(p3, 3, form.celda("Carrera", form.cmbCarrera, FormAlumno.ACADEMICOS), null);
        fila(p3, 4, form.celda("Semestre", form.cmbSemestre, FormAlumno.ACADEMICOS),
                form.celda("Promedio (0 a 10)", form.txtPromedio, FormAlumno.ACADEMICOS));
        fila(p3, 5, form.celda("Materias que cursa (marca una o más)", form.spMaterias, FormAlumno.ACADEMICOS), null);
        relleno(p3, 6);

        // ---- contenedor de tarjetas (si la ventana es chica, se desplaza) ----
        pnlCards.setOpaque(false);
        pnlCards.add(desplazable(p1), "1");
        pnlCards.add(desplazable(p2), "2");
        pnlCards.add(desplazable(p3), "3");
        add(pnlCards, BorderLayout.CENTER);

        // ---- pie: ayuda del paso + botones ----
        JPanel pie = new JPanel(new BorderLayout());
        pie.setBackground(Estilos.CREMA);
        pie.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(2, 0, 0, 0, Estilos.NEGRO),
                BorderFactory.createEmptyBorder(8, 16, 10, 16)));

        lblResumen.setFont(VtnAdministrador.TEXTO);
        lblResumen.setForeground(Estilos.AZUL_OSCURO);
        lblResumen.setBorder(BorderFactory.createEmptyBorder(0, 2, 8, 0));
        pie.add(lblResumen, BorderLayout.NORTH);

        boton(btnAnterior, false, FontAwesomeSolid.ARROW_LEFT, "Regresar al paso anterior (no se pierde lo escrito)");
        boton(btnCancelar, false, FontAwesomeSolid.TIMES, "Salir sin guardar (Esc)");
        boton(btnSiguiente, true, FontAwesomeSolid.ARROW_RIGHT, "Revisar este paso y continuar (Enter)");
        boton(btnGuardar, true, FontAwesomeSolid.SAVE, "Guardar al alumno en la base de datos (Enter)");
        btnSiguiente.setHorizontalTextPosition(JButton.LEFT); // "Siguiente →"
        btnAnterior.addActionListener(e -> anterior());
        btnCancelar.addActionListener(e -> cancelar());
        btnSiguiente.addActionListener(e -> siguiente());
        btnGuardar.addActionListener(e -> guardar());

        JPanel der = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        der.setOpaque(false);
        der.add(btnAnterior);
        der.add(btnCancelar);
        der.add(btnSiguiente);
        der.add(btnGuardar);
        pie.add(der, BorderLayout.SOUTH);
        add(pie, BorderLayout.SOUTH);

        // Esc cancela mientras el cursor esté dentro del formulario
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelar");
        getActionMap().put("cancelar", VtnAdministrador.accion(this::cancelar));
    }

    /** Panel de un paso: barra negra con el nombre, una línea de ayuda y los campos debajo. */
    private JPanel paso(Ikon icono, String titulo, String ayuda)
    {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        p.setBorder(BorderFactory.createEmptyBorder(12, 22, 6, 22));
        GridBagConstraints g = restricciones();
        g.gridwidth = 2;

        JLabel barra = new JLabel(titulo.toUpperCase());
        Estilos.estilizarBarraSeccion(barra);   // barra negra con texto blanco
        barra.setForeground(Color.WHITE);
        Estilos.icono(barra, icono, 18);
        barra.setIconTextGap(10);
        g.gridy = 0;
        g.insets = new Insets(0, 0, 6, 0);
        p.add(barra, g);

        JLabel lAyuda = new JLabel(ayuda);
        lAyuda.setFont(VtnAdministrador.TEXTO.deriveFont(14f));
        lAyuda.setForeground(Estilos.GRIS_TEXTO.darker());
        Estilos.icono(lAyuda, FontAwesomeSolid.INFO_CIRCLE, 14);
        lAyuda.setIconTextGap(8);
        g.gridy = 1;
        g.insets = new Insets(0, 2, 10, 0);
        p.add(lAyuda, g);
        return p;
    }

    private static GridBagConstraints restricciones()
    {
        GridBagConstraints g = new GridBagConstraints();
        g.fill = GridBagConstraints.HORIZONTAL;
        g.anchor = GridBagConstraints.NORTHWEST;
        g.weightx = 1;
        g.gridx = 0;
        return g;
    }

    /** Una fila con uno (a todo lo ancho) o dos campos. */
    private static void fila(JPanel p, int fila, JComponent izq, JComponent der)
    {
        GridBagConstraints g = restricciones();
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

    private static void relleno(JPanel p, int fila)
    {
        GridBagConstraints g = restricciones();
        g.gridy = fila;
        g.weighty = 1;
        p.add(javax.swing.Box.createVerticalGlue(), g);
    }

    /** Texto gris de apoyo que acompaña a un campo. */
    private static JComponent nota(String texto)
    {
        JLabel l = new JLabel("<html>" + texto + "</html>");
        l.setFont(VtnAdministrador.TEXTO.deriveFont(13f));
        l.setForeground(Estilos.GRIS_TEXTO.darker());
        Estilos.icono(l, FontAwesomeSolid.LIGHTBULB, 14);
        l.setIconTextGap(8);
        l.setBorder(BorderFactory.createEmptyBorder(22, 4, 0, 0));
        return l;
    }

    private static JScrollPane desplazable(JPanel contenido)
    {
        PanelAjustable p = new PanelAjustable(new BorderLayout());
        p.setOpaque(false);
        p.add(contenido, BorderLayout.CENTER);
        JScrollPane sp = new JScrollPane(p);
        sp.setBorder(BorderFactory.createEmptyBorder());
        sp.setOpaque(false);
        sp.getViewport().setOpaque(false);
        sp.getVerticalScrollBar().setUnitIncrement(16);
        return sp;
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

    // ==================================================================
    // NAVEGACIÓN ENTRE PASOS
    // ==================================================================
    private void actualizarVistaPasos()
    {
        ((CardLayout) pnlCards.getLayout()).show(pnlCards, String.valueOf(pasoActual));
        lblTitulo.setText("NUEVO ALUMNO  ·  PASO " + pasoActual + "/3: " + NOMBRE_PASO[pasoActual]);
        lblResumen.setText("Paso " + pasoActual + " de 3: " + AYUDA_PASO[pasoActual]);
        btnAnterior.setVisible(pasoActual > 1);
        btnSiguiente.setVisible(pasoActual < 3);
        btnGuardar.setVisible(pasoActual == 3);
        actualizarBotonPorDefecto();
        indicador.setPaso(pasoActual);
        if (alCambiarPaso != null)
        {
            alCambiarPaso.accept(pasoActual);
        }
        enfocar();
    }

    private void siguiente()
    {
        if (guardando)
        {
            return;
        }
        if (form.validar(pasoActual))
        {
            pasoActual++;
            actualizarVistaPasos();
        } else
        {
            avisarErrores();
        }
    }

    private void anterior()
    {
        if (guardando || pasoActual == 1)
        {
            return;
        }
        pasoActual--;
        actualizarVistaPasos();
    }

    /** En el pie, cuántos datos hay que corregir (en rojo). */
    private void avisarErrores()
    {
        int n = form.erroresEn(pasoActual);
        lblResumen.setText("<html><font color='#B42318'><b>" + (n == 1 ? "Falta corregir 1 dato" : "Faltan corregir " + n + " datos")
                + "</b></font> (marcados en rojo). Corrígelos y vuelve a intentar.</html>");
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
        // revisa los 3 pasos; si alguno falla, regresa a ese paso
        for (int p = 1; p <= 3; p++)
        {
            if (!form.validar(p))
            {
                pasoActual = p;
                actualizarVistaPasos();
                avisarErrores();
                int conError = p;
                // después de cambiar de paso, el cursor va al primer dato con error
                SwingUtilities.invokeLater(() -> form.validar(conError));
                return;
            }
        }

        Alumno alumno = form.leer(null);
        ocupado(true);

        // La BD puede tardar: el INSERT corre en otro hilo para no congelar la ventana
        SwingWorker<String, Void> worker = new SwingWorker<>()
        {
            @Override
            protected String doInBackground() throws AppException
            {
                log.debug("guardar alumno corre en el hilo: {}", Thread.currentThread().getName());
                return controller.agregarAlumno(alumno);
            }

            @Override
            protected void done()
            {
                ocupado(false);
                try
                {
                    String noControl = get();
                    log.info("Alumno {} registrado con No. Control {}", alumno.getNombre(), noControl);
                    alTerminar.accept(alumno); // la ventana ya lo agrega a su lista
                    preguntarQueSigue(alumno, noControl);
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    mostrarErrorAlGuardar(e);
                }
            }
        };
        worker.execute();
    }

    /**
     * Después de guardar se pregunta qué sigue, porque hay dos casos:
     * - Lo normal es registrar a UNO y volver a la lista: es la opción marcada
     * (basta con Enter) y también lo que pasa si se cierra el aviso con la X.
     * Al volver, el alumno nuevo aparece seleccionado en la tabla con su ficha.
     * - Si va a capturar varios seguidos, "Registrar otro alumno" deja el
     * formulario limpio en el paso 1, con un aviso verde del que se guardó.
     */
    private void preguntarQueSigue(Alumno alumno, String noControl)
    {
        Object[] opciones =
        {
            "Ver la lista de alumnos", "Registrar otro alumno"
        };
        int r = JOptionPane.showOptionDialog(this,
                "<html><b>" + alumno.getNombre() + "</b> quedó registrado.<br>"
                + "Su No. de control es <b>" + noControl + "</b>.<br><br>"
                + "¿Qué quieres hacer ahora?</html>",
                "Alumno registrado", JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE,
                null, opciones, opciones[0]);
        if (r == 1)
        {
            form.limpiar();
            pasoActual = 1;
            actualizarVistaPasos();
            lblExito.setText("<html><b>" + alumno.getNombre() + "</b> quedó registrado con el "
                    + "<b>No. de control " + noControl + "</b>.<br>Ya puedes capturar al siguiente. "
                    + "Cuando termines pulsa <b>Cerrar</b>.</html>");
            lblExito.setVisible(true);
            btnCancelar.setText("Cerrar");
        } else
        {
            alTerminar.accept(null); // regresa a la lista (sin preguntar: ya está guardado)
        }
    }

    /** Si el error es del correo (repetido), se marca en el campo; si no, ventanita. */
    private void mostrarErrorAlGuardar(ExecutionException e)
    {
        Throwable causa = e.getCause();
        String msg = (causa instanceof AppException) ? causa.getMessage()
                : "Error inesperado al guardar. Intenta de nuevo.";
        log.error("Error al registrar alumno", e);
        if (msg.toLowerCase().contains("correo"))
        {
            pasoActual = 1;
            actualizarVistaPasos();
            form.marcarError(form.txtCorreo, msg);
            SwingUtilities.invokeLater(form.txtCorreo::requestFocusInWindow);
            lblResumen.setText("<html><font color='#B42318'><b>No se guardó:</b></font> " + msg + "</html>");
        } else
        {
            JOptionPane.showMessageDialog(this, msg, "No se pudo guardar", JOptionPane.ERROR_MESSAGE);
        }
    }

    /** Mientras se guarda: campos y botones bloqueados, cursor de espera. */
    private void ocupado(boolean si)
    {
        guardando = si;
        form.setHabilitado(!si);
        for (JButton b : new JButton[]
        {
            btnAnterior, btnCancelar, btnSiguiente, btnGuardar
        })
        {
            b.setEnabled(!si);
        }
        btnGuardar.setText(si ? "Guardando..." : "Guardar alumno");
        lblResumen.setText(si ? "Guardando en la base de datos, espera un momento..."
                : "Paso " + pasoActual + " de 3: " + AYUDA_PASO[pasoActual]);
        setCursor(si ? Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR) : null);
    }

    /** Botón Cancelar / Cerrar y tecla Esc. */
    private void cancelar()
    {
        pedirCerrar();
    }

    /**
     * Sale del alta. Si hay datos escritos, pregunta antes de perderlos. La
     * usa también la ventana cuando el usuario pulsa otro botón o un filtro
     * mientras captura.
     *
     * @return true si se cerró; false si el usuario decidió seguir capturando
     * (o si se está guardando en este momento).
     */
    public boolean pedirCerrar()
    {
        if (guardando)
        {
            JOptionPane.showMessageDialog(this, "Espera un momento: se está guardando al alumno.",
                    "Guardando", JOptionPane.INFORMATION_MESSAGE);
            return false;
        }
        if (form.hayDatos())
        {
            Object[] opciones =
            {
                "Sí, descartar", "No, seguir capturando"
            };
            int r = JOptionPane.showOptionDialog(this,
                    "Escribiste datos del alumno nuevo que todavía no se guardan.\n¿Quieres salir y perderlos?",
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

    /**
     * Panel que se ajusta al ancho del área visible: así el formulario nunca se
     * corta a la derecha y solo se desplaza hacia abajo.
     */
    private static class PanelAjustable extends JPanel implements javax.swing.Scrollable
    {

        PanelAjustable(java.awt.LayoutManager layout)
        {
            super(layout);
        }

        @Override
        public Dimension getPreferredScrollableViewportSize()
        {
            return getPreferredSize();
        }

        @Override
        public int getScrollableUnitIncrement(java.awt.Rectangle r, int orientacion, int dir)
        {
            return 16;
        }

        @Override
        public int getScrollableBlockIncrement(java.awt.Rectangle r, int orientacion, int dir)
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

    /**
     * Indicador de pasos: ① Datos personales —— ② Domicilio —— ③ Datos
     * académicos. El paso actual va en turquesa y los terminados con palomita.
     */
    private static class IndicadorPasos extends JComponent
    {

        private static final String[] TEXTOS =
        {
            "DATOS PERSONALES", "DOMICILIO", "DATOS ACADÉMICOS"
        };
        private int paso = 1;

        IndicadorPasos()
        {
            setPreferredSize(new Dimension(420, 30));
        }

        void setPaso(int paso)
        {
            this.paso = paso;
            repaint();
        }

        @Override
        protected void paintComponent(java.awt.Graphics g0)
        {
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0.create();
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                    java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setFont(Estilos.fuente(Font.PLAIN, 18));
            java.awt.FontMetrics fm = g.getFontMetrics();
            int d = 28, y = (getHeight() - d) / 2, hueco = 10, separacion = 16;

            // ancho de cada paso (círculo + texto) y espacio que queda para las líneas
            int[] ancho = new int[3];
            int total = 0;
            for (int i = 0; i < 3; i++)
            {
                ancho[i] = d + hueco + fm.stringWidth(TEXTOS[i]);
                total += ancho[i];
            }
            int linea = Math.max(12, (getWidth() - total - 4 * separacion) / 2);
            boolean cabeTexto = linea > 12 || getWidth() >= total + 2 * (12 + 2 * separacion);

            int x = 0;
            for (int i = 0; i < 3; i++)
            {
                int n = i + 1;
                boolean actual = paso == n, hecho = paso > n;
                circulo(g, x, y, d, String.valueOf(n), actual, hecho);
                if (cabeTexto || actual)
                {
                    g.setColor(actual ? Estilos.NEGRO : (hecho ? Estilos.AZUL : Estilos.GRIS_TEXTO));
                    g.drawString(TEXTOS[i], x + d + hueco, getHeight() / 2 + fm.getAscent() / 2 - 2);
                }
                x += ancho[i];
                if (i < 2)
                {
                    g.setColor(paso > n ? Estilos.AZUL_OSCURO : new Color(0xBFD3D3));
                    g.fillRect(x + separacion, getHeight() / 2 - 1, linea, 2);
                    x += linea + 2 * separacion;
                }
            }
            g.dispose();
        }

        private void circulo(java.awt.Graphics2D g, int x, int y, int d, String n, boolean actual, boolean hecho)
        {
            g.setColor(actual ? Estilos.NARANJA : (hecho ? Estilos.AZUL_OSCURO : Color.WHITE));
            g.fillOval(x, y, d, d);
            g.setColor(Estilos.NEGRO);
            g.setStroke(new java.awt.BasicStroke(2f));
            g.drawOval(x + 1, y + 1, d - 2, d - 2);
            if (hecho)
            {
                g.setColor(Color.WHITE);
                g.setStroke(new java.awt.BasicStroke(3f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                g.drawPolyline(new int[]
                {
                    x + 8, x + 12, x + 20
                }, new int[]
                {
                    y + 14, y + 19, y + 9
                }, 3);
            } else
            {
                java.awt.FontMetrics fm = g.getFontMetrics();
                g.setColor(actual ? Estilos.NEGRO : Estilos.GRIS_TEXTO);
                g.drawString(n, x + (d - fm.stringWidth(n)) / 2, y + (d + fm.getAscent()) / 2 - 3);
            }
        }
    }
}
