package views;

import controller.AlumnoController;
import controller.CatalogoController;
import estilos.Estilos;
import exception.AppException;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;
import java.util.concurrent.ExecutionException;
import javax.swing.AbstractAction;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.ListSelectionModel;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import model.Alumno;
import model.ItemCatalogo;
import model.Sexo;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import utils.Pdf;

/**
 * Ventana principal de administración de alumnos (diseño "lista + detalle").
 *
 * Todo el CRUD se hace desde una sola pantalla:
 * - Consulta: tabla con filtros (se actualiza mientras escribes) y ficha del
 * alumno a la derecha.
 * - Alta: botón "Nuevo alumno" (Ctrl+N) abre PnlAlumno (3 pasos) en la misma
 * ventana.
 * - Edición: botón "Editar", doble clic o Enter sobre la tabla abre PnlEdicion
 * en la misma ventana (ya no es emergente); la ficha de la derecha sigue
 * mostrando cómo está guardado el alumno, para comparar.
 * - Baja: botón "Dar de baja" o tecla Supr, con confirmación (baja lógica).
 *
 * HILOS: todo lo que va a la base de datos (cargar, guardar, dar de baja) y el
 * PDF corre en un SwingWorker. Mientras tanto la ventana sigue respondiendo y
 * se muestra "Cargando..." / "Guardando...". Los filtros NO van a la base: se
 * aplican sobre la lista ya cargada, por eso son instantáneos.
 */
public class VtnAdministrador extends javax.swing.JFrame
{

    private static final Logger log = LoggerFactory.getLogger(VtnAdministrador.class);

    // primera opción de los combos: sin filtro (al abrir se ven TODOS los alumnos)
    private static final String TODAS = "Todas";
    private static final SimpleDateFormat FORMATO_FECHA = new SimpleDateFormat("dd/MM/yyyy");

    // ---------- ESTADO ----------
    private final AlumnoController controllerAdministracion;
    private final CatalogoController catalogo = new CatalogoController();

    private List<ItemCatalogo> carreras = new ArrayList<>();       // catálogo (sin el "Seleccione")
    private List<ItemCatalogo> materiasCatalogo = new ArrayList<>(); // catálogo de materias
    private List<Sexo> sexos = new ArrayList<>();                    // catálogo de sexos
    private List<Alumno> todos = new ArrayList<>();           // alumnos leídos de la base de datos
    private final List<Alumno> visibles = new ArrayList<>();  // alumnos que muestra la tabla
    private boolean cargando = false;         // true mientras se llenan los combos (no filtrar)
    private boolean datosListos = false;      // true cuando ya se leyó la base de datos
    private String alumnoAMostrar = null;     // al cerrar alta/edición: alumno a seleccionar
    private String avisoAlCerrar = null;      // y el mensaje verde que se muestra
    private FormularioIncrustado formularioActual = null; // alta o edición abierta (null si no hay)
    private boolean trabajando = false;        // dando de baja o generando PDF (evita doble clic)
    private boolean preguntandoSalida = false; // ya se está preguntando si salir del alta

    // ---------- COMPONENTES ----------
    private final JButton btnNuevo = new JButton("Nuevo alumno");
    private final JButton btnEditar = new JButton("Editar");
    private final JButton btnBaja = new JButton("Dar de baja");
    private final JButton btnPdf = new JButton("Reporte PDF");
    private final JButton btnRegresar = new JButton("Regresar");

    private final JTextField txtBuscar = campoTexto("Nombre, No. de control o correo", 22);
    private final JComboBox<String> cmbCarrera = new JComboBox<>();
    private final JComboBox<String> cmbMateria = new JComboBox<>();
    private final JSpinner spMin = new JSpinner(new SpinnerNumberModel(0.0, 0.0, 10.0, 0.5));
    private final JSpinner spMax = new JSpinner(new SpinnerNumberModel(10.0, 0.0, 10.0, 0.5));
    private final JButton btnLimpiar = new JButton("Limpiar filtros");

    private final DefaultTableModel modelo = new DefaultTableModel(
            new String[]
            {
                "No. control", "Nombre", "Carrera", "Semestre", "Promedio"
            }, 0)
    {
        @Override
        public boolean isCellEditable(int fila, int col)
        {
            return false;
        }

        @Override
        public Class<?> getColumnClass(int col)
        {
            // para ordenar bien los números (si no, "10" quedaría antes que "9")
            return col == 3 ? Integer.class : (col == 4 ? Double.class : String.class);
        }
    };
    private final JTable tabla = new JTable(modelo);
    private final JLabel lblContador = new JLabel();
    private final JLabel lblEstado = new JLabel();   // avisos breves: "Cambios guardados", etc.
    private final JPanel pnlAvisoBase = new JPanel(new BorderLayout(12, 0)); // franja ámbar: base sin actualizar
    private final JLabel lblAvisoBase = new JLabel();
    private javax.swing.Timer timerEstado;

    // área de la tabla: muestra la tabla, un aviso o el formulario de nuevo alumno
    private final JPanel areaTabla = new JPanel(new java.awt.CardLayout());
    private final JPanel pnlContenedorFormulario = new JPanel(new BorderLayout());
    private boolean modoFormularioActivo = false;
    private final JLabel lblAvisoIcono = new JLabel();
    private final JLabel lblAvisoTitulo = new JLabel();
    private final JLabel lblAvisoTexto = new JLabel();
    private final JButton btnAviso = new JButton();
    private final JLabel lblAvisoAtajo = new JLabel();
    // qué está mostrando el aviso (decide qué hace su botón)
    private static final int AVISO_SIN_ALUMNOS = 0, AVISO_SIN_RESULTADOS = 1,
            AVISO_CARGANDO = 3, AVISO_ERROR = 4;
    private int modoAviso = AVISO_CARGANDO;
    private final JButton btnAviso2 = new JButton("Nuevo alumno"); // botón secundario del aviso

    // guía que ocupa el panel derecho mientras se captura un alumno
    private final JLabel lblGuiaPaso1 = new JLabel();
    private final JLabel lblGuiaPaso2 = new JLabel();
    private final JLabel lblGuiaPaso3 = new JLabel();

    // ficha: muestra los datos del alumno o un aviso si no hay selección
    private final JPanel areaFicha = new JPanel(new java.awt.CardLayout());

    // ficha (panel derecho)
    private final JLabel lblFNombre = new JLabel();
    private final JLabel lblFControl = new JLabel();
    private final JLabel lblFCarrera = new JLabel();
    private final JLabel lblFCorreo = new JLabel();
    private final JLabel lblFFecha = new JLabel();
    private final JLabel lblFPromedio = new JLabel();
    private final JLabel lblFSexo = new JLabel();
    private final JLabel lblFSemestre = new JLabel();
    private final JLabel lblFDomicilio = new JLabel();
    private final JLabel lblFEstatus = new JLabel();
    private final JTextArea txtFMaterias = new JTextArea(4, 20);
    private final JButton btnFEditar = new JButton("Editar");
    private final JButton btnFBaja = new JButton("Dar de baja");
    private final JPanel accionesFicha = new JPanel();
    private final JLabel lblFichaGuardada = new JLabel();

    public VtnAdministrador(AlumnoController controller)
    {
        this.controllerAdministracion = controller;
        setTitle("Administración de alumnos");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setMinimumSize(new Dimension(1100, 620));
        // grande, pero sin salirse de la pantalla (descontando la barra de tareas)
        java.awt.Rectangle pantalla = java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        setSize(Math.min(1440, pantalla.width), Math.min(900, pantalla.height));

        construirInterfaz();
        pintarInactivos();
        configurarAtajos();
        mostrarFicha(null);     // sin alumno elegido: Editar y Dar de baja apagados
        cargarDatosIniciales(); // en otro hilo: la ventana aparece de inmediato

        Estilos.estilizarVentana(this); // fondo crema + centrada
        txtBuscar.requestFocusInWindow();
    }

    // ==================================================================
    // COLORES DE CONTROLES INACTIVOS
    // ==================================================================
    /** Gris oscuro legible para lo que está desactivado (antes se veía casi blanco). */
    static final Color INACTIVO = new Color(0x56696C);
    /** Fondo gris muy suave: se nota que está apagado, pero se lee bien. */
    static final Color FONDO_INACTIVO = new Color(0xE9EEEF);

    /**
     * Swing pinta lo desactivado en gris muy clarito y los combos en azul
     * pálido. Aquí se les pone un gris oscuro y un fondo gris suave para que
     * el usuario los lea bien y aun así entienda que no se pueden usar.
     */
    private void pintarInactivos()
    {
        javax.swing.UIManager.put("ComboBox.disabledForeground", INACTIVO);
        javax.swing.UIManager.put("ComboBox.disabledBackground", FONDO_INACTIVO);

        for (JButton b : new JButton[]
        {
            btnNuevo, btnEditar, btnBaja, btnPdf, btnRegresar, btnFEditar, btnFBaja, btnLimpiar
        })
        {
            if (b.getUI() instanceof javax.swing.plaf.metal.MetalButtonUI)
            {
                b.setUI(new javax.swing.plaf.metal.MetalButtonUI()
                {
                    @Override
                    protected Color getDisabledTextColor()
                    {
                        return INACTIVO;
                    }
                });
            }
            if (b.getIcon() != null)
            {
                b.setDisabledIcon(iconoInactivo(b.getIcon()));
            }
            if (b == btnLimpiar)
            {
                continue; // es un enlace: no lleva fondo
            }
            Color fondoNormal = b.getBackground();
            b.addPropertyChangeListener("enabled", e ->
                    b.setBackground(b.isEnabled() ? fondoNormal : FONDO_INACTIVO));
            // el estilo cambia el fondo al pasar el mouse; si está apagado, se queda gris
            b.addMouseListener(new MouseAdapter()
            {
                @Override
                public void mouseEntered(MouseEvent e)
                {
                    if (!b.isEnabled())
                    {
                        b.setBackground(FONDO_INACTIVO);
                    }
                }

                @Override
                public void mouseExited(MouseEvent e)
                {
                    if (!b.isEnabled())
                    {
                        b.setBackground(FONDO_INACTIVO);
                    }
                }
            });
            if (!b.isEnabled())
            {
                b.setBackground(FONDO_INACTIVO);
            }
        }

        txtBuscar.setDisabledTextColor(INACTIVO);
        for (JSpinner sp : new JSpinner[]
        {
            spMin, spMax
        })
        {
            if (sp.getEditor() instanceof JSpinner.DefaultEditor)
            {
                ((JSpinner.DefaultEditor) sp.getEditor()).getTextField().setDisabledTextColor(INACTIVO);
            }
        }
    }

    /** Mismo icono, pero pintado del gris de "inactivo". */
    private static javax.swing.Icon iconoInactivo(javax.swing.Icon base)
    {
        return new javax.swing.Icon()
        {
            @Override
            public int getIconWidth()
            {
                return base.getIconWidth();
            }

            @Override
            public int getIconHeight()
            {
                return base.getIconHeight();
            }

            @Override
            public void paintIcon(java.awt.Component c, java.awt.Graphics g, int x, int y)
            {
                int w = Math.max(1, getIconWidth()), h = Math.max(1, getIconHeight());
                java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h,
                        java.awt.image.BufferedImage.TYPE_INT_ARGB);
                java.awt.Graphics2D gi = img.createGraphics();
                base.paintIcon(c, gi, 0, 0);
                gi.setComposite(java.awt.AlphaComposite.SrcIn);
                gi.setColor(INACTIVO);
                gi.fillRect(0, 0, w, h);
                gi.dispose();
                g.drawImage(img, x, y, null);
            }
        };
    }

    // ==================================================================
    // CONSTRUCCIÓN DE LA INTERFAZ
    // ==================================================================
    private void construirInterfaz()
    {
        JPanel raiz = new JPanel(new BorderLayout());
        raiz.setBackground(Estilos.CREMA);
        setContentPane(raiz);

        JPanel norte = new JPanel(new BorderLayout());
        norte.add(crearBarraAcciones(), BorderLayout.NORTH);
        norte.add(crearBarraFiltros(), BorderLayout.SOUTH);
        raiz.add(norte, BorderLayout.NORTH);

        JPanel centro = new JPanel(new BorderLayout(14, 0));
        centro.setOpaque(false);
        centro.setBorder(BorderFactory.createEmptyBorder(16, 16, 12, 16));
        centro.add(crearAvisoBase(), BorderLayout.NORTH);
        centro.add(crearTabla(), BorderLayout.CENTER);
        centro.add(crearFicha(), BorderLayout.EAST);
        raiz.add(centro, BorderLayout.CENTER);

        lblContador.setFont(TEXTO.deriveFont(13f));
        lblContador.setForeground(Estilos.AZUL_OSCURO);
        lblEstado.setFont(TEXTO.deriveFont(Font.BOLD, 13f));
        lblEstado.setForeground(new Color(0x1D7A3A));
        JPanel barraEstado = new JPanel(new BorderLayout());
        barraEstado.setOpaque(false);
        barraEstado.setBorder(BorderFactory.createEmptyBorder(0, 16, 10, 16));
        barraEstado.add(lblContador, BorderLayout.WEST);
        barraEstado.add(lblEstado, BorderLayout.EAST);
        raiz.add(barraEstado, BorderLayout.SOUTH);
    }

    /**
     * Barra superior: título y acciones principales.
     */
    private JPanel crearBarraAcciones()
    {
        JPanel barra = new JPanel(new BorderLayout());
        barra.setBackground(Estilos.AZUL_OSCURO);
        barra.setBorder(BorderFactory.createEmptyBorder(12, 20, 12, 20));

        JPanel izq = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        izq.setOpaque(false);
        JLabel titulo = new JLabel("ALUMNOS");
        titulo.setFont(Estilos.fuente(Font.PLAIN, 40));
        titulo.setForeground(Color.WHITE);
        titulo.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 14));
        izq.add(titulo);

        // mismos botones del proyecto: principal turquesa, normales blancos
        Estilos.estilizarBotonPrincipal(btnNuevo);
        Estilos.estilizarBoton(btnEditar);
        Estilos.estilizarBoton(btnBaja);
        Estilos.estilizarBoton(btnPdf);
        Estilos.estilizarBoton(btnRegresar);
        for (JButton b : new JButton[]
        {
            btnNuevo, btnEditar, btnBaja, btnPdf, btnRegresar
        })
        {
            compactar(b, 20);
        }
        Estilos.icono(btnNuevo, FontAwesomeSolid.USER_PLUS, 18);
        Estilos.icono(btnEditar, FontAwesomeSolid.PENCIL_ALT, 18);
        Estilos.icono(btnBaja, FontAwesomeSolid.TRASH, 18);
        Estilos.icono(btnPdf, FontAwesomeSolid.FILE_PDF, 18);
        Estilos.icono(btnRegresar, FontAwesomeSolid.ARROW_LEFT, 18);

        btnNuevo.setToolTipText("Registrar un alumno nuevo (Ctrl+N)");
        btnEditar.setToolTipText("Editar al alumno elegido en la tabla (también: doble clic o Enter)");
        btnBaja.setToolTipText("Dar de baja al alumno elegido en la tabla (también: tecla Supr)");
        btnPdf.setToolTipText("Generar PDF con los alumnos que se ven en la tabla");

        // Los botones NUNCA se apagan: si falta algo (elegir un alumno, que carguen
        // los datos...), al pulsarlos se explica qué hacer. Si el alta está abierta,
        // primero se pregunta si salir de ella (solo si hay datos escritos).
        btnNuevo.addActionListener(e ->
        {
            if (formularioActual instanceof PnlAlumno)
            {
                formularioActual.enfocar(); // el alta ya está abierta
            } else
            {
                despuesDeSalirDelFormulario(this::nuevoAlumno);
            }
        });
        btnEditar.addActionListener(e ->
        {
            if (formularioActual instanceof PnlEdicion)
            {
                formularioActual.enfocar(); // ya se está editando
            } else
            {
                despuesDeSalirDelFormulario(this::editarSeleccionado);
            }
        });
        btnBaja.addActionListener(e -> despuesDeSalirDelFormulario(this::darBajaSeleccionado));
        btnPdf.addActionListener(e -> despuesDeSalirDelFormulario(this::generarReportePdf));
        btnRegresar.addActionListener(e -> despuesDeSalirDelFormulario(this::regresar));

        // grupos: [Nuevo] | [Editar, Dar de baja]  ...  [Reporte PDF, Regresar]
        izq.add(btnNuevo);
        izq.add(separadorVertical());
        izq.add(btnEditar);
        izq.add(btnBaja);

        JPanel der = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        der.setOpaque(false);
        der.add(btnPdf);
        der.add(btnRegresar);

        // centrado vertical para que los dos grupos queden a la misma altura
        JPanel derCentrado = new JPanel(new GridBagLayout());
        derCentrado.setOpaque(false);
        derCentrado.add(der);
        JPanel izqCentrado = new JPanel(new GridBagLayout());
        izqCentrado.setOpaque(false);
        izqCentrado.add(izq);

        barra.add(izqCentrado, BorderLayout.WEST);
        barra.add(derCentrado, BorderLayout.EAST);
        return barra;
    }

    /**
     * Filtros en una sola línea. La tabla se actualiza al momento.
     */
    private JPanel crearBarraFiltros()
    {
        // una sola fila: el buscador se estira y lo demás conserva su tamaño
        JPanel filtros = new JPanel(new GridBagLayout())
        {
            private int col = 0;

            @Override
            public java.awt.Component add(java.awt.Component c)
            {
                GridBagConstraints g = new GridBagConstraints();
                g.gridx = col++;
                g.insets = new Insets(12, 5, 12, 5);
                g.fill = GridBagConstraints.HORIZONTAL;
                g.weightx = (c == txtBuscar) ? 1 : 0;
                super.add(c, g);
                return c;
            }
        };
        filtros.setBackground(Estilos.CREMA_CLARO);
        filtros.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, Estilos.NEGRO),
                BorderFactory.createEmptyBorder(0, 14, 0, 14)));

        JLabel lupa = etiqueta("Buscar");
        Estilos.icono(lupa, FontAwesomeSolid.SEARCH, 16);
        filtros.add(lupa);
        Estilos.estilizarCampo(txtBuscar);
        txtBuscar.setFont(TEXTO);
        txtBuscar.setMinimumSize(new Dimension(150, txtBuscar.getPreferredSize().height));
        txtBuscar.setPreferredSize(new Dimension(220, txtBuscar.getPreferredSize().height));
        txtBuscar.setToolTipText("Escribe un nombre, un No. de control o un correo (Ctrl+F)");
        filtros.add(txtBuscar);

        // separador y texto "Filtrar por": la búsqueda queda separada de los filtros
        JPanel divisor = new JPanel();
        divisor.setBackground(Estilos.AZUL_SUAVE);
        divisor.setPreferredSize(new Dimension(1, 28));
        divisor.setMinimumSize(new Dimension(1, 28));
        filtros.add(divisor);
        JLabel filtrarPor = new JLabel("Filtrar por");
        filtrarPor.setFont(TEXTO.deriveFont(13f));
        filtrarPor.setForeground(Estilos.GRIS_TEXTO);
        filtros.add(filtrarPor);

        JLabel lCarrera = etiqueta("Carrera");
        Estilos.icono(lCarrera, FontAwesomeSolid.BOOK, 16);
        filtros.add(lCarrera);
        FormAlumno.estilizarCombo(cmbCarrera); // letra normal y "Elige…" en gris
        cmbCarrera.setPreferredSize(new Dimension(180, cmbCarrera.getPreferredSize().height));
        cmbCarrera.setMinimumSize(new Dimension(110, cmbCarrera.getPreferredSize().height));
        filtros.add(cmbCarrera);

        JLabel lMateria = etiqueta("Materia");
        Estilos.icono(lMateria, FontAwesomeSolid.GRADUATION_CAP, 16);
        filtros.add(lMateria);
        FormAlumno.estilizarCombo(cmbMateria); // letra normal y "Elige…" en gris
        cmbMateria.setPreferredSize(new Dimension(180, cmbMateria.getPreferredSize().height));
        cmbMateria.setMinimumSize(new Dimension(100, cmbMateria.getPreferredSize().height));
        filtros.add(cmbMateria);

        JLabel lPromedio = etiqueta("Promedio");
        Estilos.icono(lPromedio, FontAwesomeSolid.CHART_LINE, 16);
        filtros.add(lPromedio);
        Estilos.estilizarSpinner(spMin);
        Estilos.estilizarSpinner(spMax);
        spMin.setPreferredSize(new Dimension(72, spMin.getPreferredSize().height));
        spMax.setPreferredSize(new Dimension(72, spMax.getPreferredSize().height));
        spMin.setToolTipText("Promedio mínimo (0 a 10)");
        spMax.setToolTipText("Promedio máximo (0 a 10)");
        filtros.add(spMin);
        filtros.add(etiqueta("a"));
        filtros.add(spMax);

        // "Limpiar filtros" como enlace: es una acción secundaria
        btnLimpiar.setText("Limpiar");
        btnLimpiar.setToolTipText("Quitar todos los filtros");
        java.util.Map<java.awt.font.TextAttribute, Object> subrayado = new java.util.HashMap<>();
        subrayado.put(java.awt.font.TextAttribute.UNDERLINE, java.awt.font.TextAttribute.UNDERLINE_ON);
        btnLimpiar.setFont(TEXTO.deriveFont(14f).deriveFont(subrayado));
        btnLimpiar.setMargin(new Insets(0, 0, 0, 0));
        btnLimpiar.setForeground(Estilos.AZUL);
        btnLimpiar.setContentAreaFilled(false);
        btnLimpiar.setBorderPainted(false);
        btnLimpiar.setFocusPainted(false);
        btnLimpiar.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        Estilos.icono(btnLimpiar, FontAwesomeSolid.BROOM, 14);
        btnLimpiar.setMinimumSize(btnLimpiar.getPreferredSize()); // que nunca se corte
        btnLimpiar.addActionListener(e -> despuesDeSalirDelFormulario(this::limpiarFiltros));
        filtros.add(btnLimpiar);

        txtBuscar.getDocument().addDocumentListener(new DocumentListener()
        {
            @Override
            public void insertUpdate(DocumentEvent e)
            {
                filtroCambiado();
            }

            @Override
            public void removeUpdate(DocumentEvent e)
            {
                filtroCambiado();
            }

            @Override
            public void changedUpdate(DocumentEvent e)
            {
                filtroCambiado();
            }
        });
        cmbCarrera.addActionListener(e -> filtroCambiado());
        cmbMateria.addActionListener(e -> filtroCambiado());
        spMin.addChangeListener(e -> filtroCambiado());
        spMax.addChangeListener(e -> filtroCambiado());
        return filtros;
    }

    private JPanel crearTabla()
    {
        // tabla con el estilo del proyecto: encabezado negro y selección turquesa
        Estilos.estilizarTabla(tabla);
        tabla.setFont(TEXTO);               // filas en letra normal (más legible)
        tabla.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        tabla.setFillsViewportHeight(true);
        tabla.getTableHeader().setReorderingAllowed(false);
        tabla.getTableHeader().setPreferredSize(new Dimension(0, 40));
        tabla.setRowHeight(40);
        tabla.setShowVerticalLines(false);
        tabla.setGridColor(new Color(0xE3EEEE));
        tabla.setIntercellSpacing(new Dimension(0, 1));
        tabla.getTableHeader().setToolTipText("Clic en un encabezado para ordenar");

        // clic en el encabezado = ordenar (reemplaza el combo "Ordenar por")
        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(modelo);
        tabla.setRowSorter(sorter);

        tabla.getColumnModel().getColumn(0).setPreferredWidth(110);
        tabla.getColumnModel().getColumn(1).setPreferredWidth(250);
        tabla.getColumnModel().getColumn(2).setPreferredWidth(330);
        tabla.getColumnModel().getColumn(3).setPreferredWidth(85);
        tabla.getColumnModel().getColumn(4).setPreferredWidth(90);

        // celdas con espacio a los lados y renglones alternados (más fácil seguir una fila)
        DefaultTableCellRenderer celda = new CeldaTabla(CeldaTabla.TEXTO);
        for (int i = 0; i < 3; i++)
        {
            tabla.getColumnModel().getColumn(i).setCellRenderer(celda);
        }
        tabla.getColumnModel().getColumn(3).setCellRenderer(new CeldaTabla(CeldaTabla.SEMESTRE));
        tabla.getColumnModel().getColumn(4).setCellRenderer(new CeldaTabla(CeldaTabla.PROMEDIO));

        tabla.getSelectionModel().addListSelectionListener(e ->
                {
                    if (!e.getValueIsAdjusting())
                    {
                        mostrarFicha(seleccionado());
                    }
        });
        tabla.addMouseListener(new MouseAdapter()
        {
            @Override
            public void mouseClicked(MouseEvent e)
            {
                if (e.getClickCount() == 2 && tabla.rowAtPoint(e.getPoint()) >= 0)
                {
                    editarSeleccionado();
                }
            }
        });

        JScrollPane scroll = new JScrollPane(tabla);
        scroll.getViewport().setBackground(Estilos.CREMA_CLARO);
        scroll.setBorder(BorderFactory.createEmptyBorder());

        // tarjeta con borde negro y sombra, como las demás pantallas
        JPanel tarjeta = new JPanel(new BorderLayout());
        Estilos.estilizarPanelConSombra(tarjeta);
        pnlContenedorFormulario.setOpaque(false);
        areaTabla.setOpaque(false);
        areaTabla.add(scroll, "tabla");
        areaTabla.add(crearAvisoTabla(), "aviso");
        areaTabla.add(pnlContenedorFormulario, "formulario");
        tarjeta.add(areaTabla, BorderLayout.CENTER);
        return tarjeta;
    }

    /**
     * Aviso que ocupa el lugar de la tabla cuando está vacía: así el inicio
     * no se ve "roto" y el usuario sabe qué hacer.
     */
    private JPanel crearAvisoTabla()
    {
        JPanel aviso = new JPanel(new GridBagLayout());
        aviso.setBackground(Estilos.CREMA_CLARO);

        lblAvisoIcono.setOpaque(false);
        lblAvisoIcono.setHorizontalAlignment(SwingConstants.CENTER);
        lblAvisoIcono.setForeground(Estilos.AZUL);
        lblAvisoIcono.setPreferredSize(new Dimension(92, 92));
        lblAvisoIcono.setBorder(BorderFactory.createEmptyBorder());

        lblAvisoTitulo.setFont(Estilos.fuente(Font.PLAIN, 32));
        lblAvisoTitulo.setForeground(Estilos.NEGRO);
        lblAvisoTexto.setFont(TEXTO);
        lblAvisoTexto.setForeground(Estilos.GRIS_TEXTO);
        lblAvisoTexto.setHorizontalAlignment(SwingConstants.CENTER);
        lblAvisoAtajo.setFont(TEXTO.deriveFont(13f));
        lblAvisoAtajo.setForeground(Estilos.GRIS_TEXTO);

        Estilos.estilizarBotonPrincipal(btnAviso);
        compactar(btnAviso, 22);
        btnAviso.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Estilos.NEGRO, 2),
                BorderFactory.createEmptyBorder(8, 20, 8, 20)));
        btnAviso.addActionListener(e ->
        {
            switch (modoAviso)
            {
                case AVISO_SIN_ALUMNOS:
                    nuevoAlumno();
                    break;
                case AVISO_SIN_RESULTADOS:
                    limpiarFiltros();
                    break;
                case AVISO_ERROR:
                    cargarDatosIniciales(); // "Reintentar"
                    break;
                default:
                    break;
            }
        });
        Estilos.estilizarBoton(btnAviso2);
        compactar(btnAviso2, 22);
        btnAviso2.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Estilos.NEGRO, 2),
                BorderFactory.createEmptyBorder(8, 20, 8, 20)));
        Estilos.icono(btnAviso2, FontAwesomeSolid.USER_PLUS, 18);
        btnAviso2.addActionListener(e -> nuevoAlumno());
        btnAviso2.setVisible(false);

        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.insets = new Insets(0, 0, 14, 0);
        g.gridy = 0;
        aviso.add(circulo(lblAvisoIcono), g);
        g.gridy = 1;
        g.insets = new Insets(0, 0, 8, 0);
        aviso.add(lblAvisoTitulo, g);
        g.gridy = 2;
        g.insets = new Insets(0, 0, 18, 0);
        aviso.add(lblAvisoTexto, g);
        g.gridy = 3;
        g.insets = new Insets(0, 0, 8, 0);
        JPanel botonesAviso = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 0));
        botonesAviso.setOpaque(false);
        botonesAviso.add(btnAviso);
        botonesAviso.add(btnAviso2);
        aviso.add(botonesAviso, g);
        g.gridy = 4;
        aviso.add(lblAvisoAtajo, g);
        return aviso;
    }

    /**
     * Pone el ícono dentro de un círculo de color suave.
     */
    private JPanel circulo(JLabel icono)
    {
        JPanel c = new JPanel(new BorderLayout())
        {
            @Override
            protected void paintComponent(java.awt.Graphics g)
            {
                java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,
                        java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(Estilos.HOVER_SUAVE);
                g2.fillOval(0, 0, getWidth() - 1, getHeight() - 1);
                g2.dispose();
            }
        };
        c.setOpaque(false);
        c.setPreferredSize(new Dimension(92, 92));
        c.add(icono, BorderLayout.CENTER);
        return c;
    }

    /**
     * Ajusta el aviso: sin alumnos registrados, o sin resultados por filtros.
     */
    private void mostrarAviso(boolean sinAlumnos)
    {
        if (modoFormularioActivo)
        {
            return;
        }
        modoAviso = sinAlumnos ? AVISO_SIN_ALUMNOS : AVISO_SIN_RESULTADOS;
        btnAviso.setVisible(true);
        btnAviso2.setVisible(false);
        if (sinAlumnos)
        {
            Estilos.icono(lblAvisoIcono, FontAwesomeSolid.USERS, 44);
            lblAvisoTitulo.setText("AÚN NO HAY ALUMNOS REGISTRADOS");
            lblAvisoTexto.setText("<html><div style='text-align:center;width:360px'>Cuando registres alumnos aparecerán aquí. "
                    + "Podrás buscarlos, filtrarlos y ver su ficha con un clic.<br><br>"
                    + "Empieza con el botón de abajo: te pedirá los datos en 3 pasos.</div></html>");
            btnAviso.setText("Registrar el primer alumno");
            Estilos.icono(btnAviso, FontAwesomeSolid.USER_PLUS, 18);
            lblAvisoAtajo.setText("o presiona Ctrl + N");
        } else
        {
            Estilos.icono(lblAvisoIcono, FontAwesomeSolid.SEARCH, 40);
            lblAvisoTitulo.setText("NINGÚN ALUMNO COINCIDE");
            lblAvisoTexto.setText("<html><div style='text-align:center;width:340px'>Prueba con otro nombre o número de control, "
                    + "o quita algunos filtros.</div></html>");
            btnAviso.setText("Limpiar filtros");
            Estilos.icono(btnAviso, FontAwesomeSolid.BROOM, 18);
            lblAvisoAtajo.setText(" ");
        }
        ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "aviso");
    }

    /**
     * Aviso mientras se lee la base de datos (lo pone el SwingWorker).
     */
    private void mostrarCargando(String texto)
    {
        if (modoFormularioActivo)
        {
            return;
        }
        modoAviso = AVISO_CARGANDO;
        Estilos.icono(lblAvisoIcono, FontAwesomeSolid.HOURGLASS_HALF, 40);
        lblAvisoTitulo.setText("CARGANDO...");
        lblAvisoTexto.setText("<html><div style='text-align:center;width:360px'>" + texto + "</div></html>");
        btnAviso.setVisible(false);
        btnAviso2.setVisible(false);
        lblAvisoAtajo.setText(" ");
        ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "aviso");
    }

    /**
     * Aviso cuando no se pudo leer la base de datos: dice qué pasó y deja
     * reintentar con un clic (sin cerrar el programa).
     */
    private void mostrarErrorCarga(String mensaje)
    {
        modoAviso = AVISO_ERROR;
        boolean faltaActualizar = mensaje.contains(exception.MensajesError.ACTUALIZAR_BD);
        Estilos.icono(lblAvisoIcono, faltaActualizar ? FontAwesomeSolid.DATABASE : FontAwesomeSolid.PLUG, 40);
        lblAvisoTitulo.setText(faltaActualizar ? "FALTA ACTUALIZAR LA BASE DE DATOS" : "NO SE PUDO CONECTAR");
        lblAvisoTexto.setText("<html><div style='text-align:center;width:380px'>" + mensaje + "</div></html>");
        btnAviso.setText("Reintentar");
        Estilos.icono(btnAviso, FontAwesomeSolid.REDO, 18);
        btnAviso.setVisible(true);
        btnAviso2.setVisible(false);
        lblAvisoAtajo.setText(faltaActualizar
                ? "Después de ejecutarlo, pulsa Reintentar (no hace falta cerrar el programa)."
                : "Si el problema sigue, avisa a quien administra la base de datos.");
        ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "aviso");
        lblContador.setText(faltaActualizar ? "La base de datos necesita actualizarse" : "Sin conexión con la base de datos");
    }

    /**
     * Mientras se captura un alumno NADA se apaga: si el usuario usa otro botón
     * o un filtro, se le pregunta si quiere salir del alta (solo si escribió
     * algo), y luego se hace lo que pidió. Aquí solo se cambia el texto de abajo.
     */
    private void bloquear(String mensaje)
    {
        if (mensaje != null)
        {
            lblContador.setText(mensaje + "  ·  Puedes usar cualquier botón: "
                    + "si hay algo sin guardar, te preguntaremos antes de salir.");
        }
    }

    /**
     * Si el alta está abierta, primero pide salir de ella (pregunta solo si hay
     * datos escritos) y después hace la acción. Si el usuario decide seguir
     * capturando, no se hace nada.
     */
    private void despuesDeSalirDelFormulario(Runnable accion)
    {
        if (salirDelFormulario())
        {
            accion.run();
        }
    }

    /** true si no hay alta/edición abierta o si el usuario aceptó salir de ella. */
    private boolean salirDelFormulario()
    {
        if (!modoFormularioActivo || formularioActual == null)
        {
            return true;
        }
        if (preguntandoSalida)
        {
            return false;
        }
        preguntandoSalida = true;
        try
        {
            return formularioActual.pedirCerrar();
        } finally
        {
            preguntandoSalida = false;
        }
    }

    /**
     * Un filtro cambió. Si el alta está abierta, usar la búsqueda o un filtro
     * significa "quiero ver la lista": se ofrece salir del alta y luego se
     * filtra. (invokeLater: no se abre una ventanita a media escritura.)
     */
    private void filtroCambiado()
    {
        if (cargando)
        {
            return;
        }
        if (modoFormularioActivo)
        {
            if (!preguntandoSalida)
            {
                javax.swing.SwingUtilities.invokeLater(() ->
                {
                    if (modoFormularioActivo)
                    {
                        salirDelFormulario(); // al cerrar, mostrarVistaAlumnos() ya aplica los filtros
                    }
                });
            }
            return;
        }
        aplicarFiltros();
    }

    /**
     * Antes de editar o dar de baja: el alumno elegido. Si no hay ninguno, se
     * explica qué hacer (en vez de tener el botón apagado sin decir por qué).
     */
    private Alumno alumnoElegido(String accion)
    {
        if (!datosDisponibles())
        {
            return null;
        }
        Alumno a = seleccionado();
        if (a != null)
        {
            return a;
        }
        String msg;
        if (todos.isEmpty())
        {
            msg = "Todavía no hay alumnos registrados.\n"
                    + "Usa el botón «Nuevo alumno» para agregar el primero.";
        } else if (visibles.isEmpty())
        {
            msg = "Ningún alumno coincide con la búsqueda o los filtros.\n"
                    + "Pulsa «Limpiar» para ver a todos y después elige uno.";
        } else
        {
            msg = "Primero elige al alumno que quieres " + accion + ":\n"
                    + "haz clic en su renglón de la tabla y vuelve a pulsar el botón.\n\n"
                    + "Si no lo ves, escribe su nombre o No. de control en «Buscar».";
        }
        JOptionPane.showMessageDialog(this, msg, "Elige un alumno", JOptionPane.INFORMATION_MESSAGE);
        tabla.requestFocusInWindow();
        return null;
    }

    /**
     * Antes de abrir el alta o la edición: si a la base le falta la columna o
     * la tabla nuevas, se avisa ANTES de que el usuario capture todo.
     */
    private boolean baseListaParaGuardar(String accion)
    {
        String falta = controllerAdministracion.getFaltaEnBase();
        if (falta == null)
        {
            return true;
        }
        JOptionPane.showMessageDialog(this, "Para " + accion + " primero hay que actualizar la base de datos:\n"
                + "le falta " + falta + ".\n\n"
                + "1. Abre la conexión de Aiven (NetBeans > Services) y ejecuta\n"
                + "    sql/Complemento_BD_existente.sql  (no borra nada).\n"
                + "2. Pulsa «Ya lo ejecuté: revisar de nuevo» en la franja amarilla.",
                "Falta actualizar la base de datos", JOptionPane.WARNING_MESSAGE);
        return false;
    }

    /**
     * ¿Ya se leyó la base de datos? Si todavía carga o no hubo conexión, lo
     * explica y devuelve false.
     */
    private boolean datosDisponibles()
    {
        if (datosListos)
        {
            return true;
        }
        JOptionPane.showMessageDialog(this, modoAviso == AVISO_ERROR
                ? "Todavía no se pudo leer la base de datos, así que esto no se puede hacer aún.\n"
                + "Lee el aviso del centro de la pantalla y pulsa «Reintentar»."
                : "Un momento: se están cargando los datos de la base. Intenta de nuevo en unos segundos.",
                "Espera un momento", JOptionPane.INFORMATION_MESSAGE);
        return false;
    }

    /**
     * Franja ámbar arriba de la tabla. Solo aparece si la base de Aiven aún no
     * tiene lo que pide el formulario (fecha de nacimiento / materias). Los
     * alumnos se ven igual; la franja dice qué ejecutar y deja revisar de nuevo.
     */
    private JPanel crearAvisoBase()
    {
        pnlAvisoBase.setBackground(new Color(0xFFF4DB));
        pnlAvisoBase.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createCompoundBorder(
                        BorderFactory.createEmptyBorder(0, 0, 12, 0),
                        BorderFactory.createLineBorder(new Color(0xC27C0E), 2)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        lblAvisoBase.setFont(TEXTO.deriveFont(14f));
        lblAvisoBase.setForeground(new Color(0xC27C0E));          // el ícono toma este color
        Estilos.icono(lblAvisoBase, FontAwesomeSolid.EXCLAMATION_TRIANGLE, 18);
        lblAvisoBase.setForeground(new Color(0x5C3A00));          // y el texto, café oscuro (se lee mejor)
        lblAvisoBase.setIconTextGap(10);
        JButton revisar = new JButton("Ya lo ejecuté: revisar de nuevo");
        Estilos.estilizarBoton(revisar);
        compactar(revisar, 16);
        Estilos.icono(revisar, FontAwesomeSolid.REDO, 14);
        revisar.addActionListener(e -> despuesDeSalirDelFormulario(this::cargarDatosIniciales));
        JPanel der = new JPanel(new GridBagLayout());
        der.setOpaque(false);
        der.add(revisar);
        pnlAvisoBase.add(lblAvisoBase, BorderLayout.CENTER);
        pnlAvisoBase.add(der, BorderLayout.EAST);
        pnlAvisoBase.setVisible(false);
        return pnlAvisoBase;
    }

    /** Muestra u oculta la franja según lo que encontró el DAO en la última lectura. */
    private void actualizarAvisoBase()
    {
        String falta = controllerAdministracion.getFaltaEnBase();
        pnlAvisoBase.setVisible(falta != null);
        if (falta != null)
        {
            lblAvisoBase.setText("<html><b>Tus alumnos se ven, pero a la base le falta " + falta + ".</b><br>"
                    + "Para <b>registrar o editar</b> alumnos, ejecuta en Aiven "
                    + "<b>sql/Complemento_BD_existente.sql</b> (no borra nada).</html>");
        }
    }

    /**
     * Ficha del alumno seleccionado, con sus acciones al alcance.
     */
    private JPanel crearFicha()
    {
        JPanel tarjeta = new JPanel(new BorderLayout());
        Estilos.estilizarPanelConSombra(tarjeta);
        tarjeta.setPreferredSize(new Dimension(380, 0));
        JPanel ficha = new PanelAjustable(new GridBagLayout());
        ficha.setOpaque(false);
        ficha.setBorder(BorderFactory.createEmptyBorder(16, 20, 4, 20));

        lblFNombre.setFont(Estilos.fuente(Font.PLAIN, 30));
        lblFNombre.setForeground(Estilos.NEGRO);
        lblFControl.setFont(TEXTO.deriveFont(14f));
        lblFControl.setForeground(Estilos.GRIS_TEXTO);
        lblFPromedio.setFont(Estilos.fuente(Font.PLAIN, 40));
        lblFPromedio.setForeground(Estilos.AZUL);

        txtFMaterias.setFont(TEXTO);
        txtFMaterias.setForeground(Estilos.NEGRO);
        txtFMaterias.setEditable(false);
        txtFMaterias.setLineWrap(true);
        txtFMaterias.setWrapStyleWord(true);
        txtFMaterias.setOpaque(false);
        txtFMaterias.setBorder(BorderFactory.createEmptyBorder());

        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.anchor = GridBagConstraints.NORTHWEST;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.weightx = 1;

        // No. de control y, abajo, el estatus como etiqueta de color
        lblFEstatus.setOpaque(true);
        lblFEstatus.setFont(Estilos.fuente(Font.PLAIN, 14));
        JPanel control = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 0));
        control.setOpaque(false);
        control.add(lblFEstatus);
        JPanel identidad = new JPanel(new java.awt.GridLayout(0, 1, 0, 2));
        identidad.setOpaque(false);
        identidad.add(lblFControl);
        identidad.add(control);
        JPanel izquierda = new JPanel(new BorderLayout(0, 4));
        izquierda.setOpaque(false);
        izquierda.add(lblFNombre, BorderLayout.CENTER);
        izquierda.add(identidad, BorderLayout.SOUTH);

        // promedio destacado en un recuadro (lo primero que se busca de un alumno)
        JPanel promBox = new JPanel(new BorderLayout());
        promBox.setBackground(Estilos.HOVER_SUAVE);
        promBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Estilos.AZUL_SUAVE, 1),
                BorderFactory.createEmptyBorder(4, 10, 6, 10)));
        lblFPromedio.setHorizontalAlignment(SwingConstants.CENTER);
        JLabel lProm = new JLabel("PROMEDIO", SwingConstants.CENTER);
        lProm.setFont(Estilos.fuente(Font.PLAIN, 14));
        lProm.setForeground(Estilos.GRIS_TEXTO.darker());
        promBox.add(lblFPromedio, BorderLayout.CENTER);
        promBox.add(lProm, BorderLayout.SOUTH);
        JPanel promArriba = new JPanel(new BorderLayout());
        promArriba.setOpaque(false);
        promArriba.add(promBox, BorderLayout.NORTH);

        JPanel cabecera = new JPanel(new BorderLayout(12, 0));
        cabecera.setOpaque(false);
        cabecera.add(izquierda, BorderLayout.CENTER);
        cabecera.add(promArriba, BorderLayout.EAST);
        cabecera.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, new Color(0xE3EEEE)),
                BorderFactory.createEmptyBorder(0, 0, 10, 0)));
        g.gridy = 0;
        g.insets = new Insets(0, 0, 10, 0);
        ficha.add(cabecera, g);

        // cada dato con su título arriba y el valor abajo (menos amontonado)
        g.insets = new Insets(0, 0, 8, 0);
        g.gridy = 2;
        ficha.add(dato("Carrera", FontAwesomeSolid.BOOK, lblFCarrera), g);
        // semestre y sexo son cortos: van juntos en una fila
        JPanel dosColumnas = new JPanel(new java.awt.GridLayout(1, 2, 12, 0));
        dosColumnas.setOpaque(false);
        dosColumnas.add(dato("Semestre", FontAwesomeSolid.LAYER_GROUP, lblFSemestre));
        dosColumnas.add(dato("Sexo", FontAwesomeSolid.VENUS_MARS, lblFSexo));
        g.insets = new Insets(0, 0, 8, 0);
        g.gridy = 3;
        ficha.add(dosColumnas, g);
        g.gridy = 4;
        ficha.add(dato("Correo", FontAwesomeSolid.ENVELOPE, lblFCorreo), g);
        g.gridy = 5;
        ficha.add(dato("Nacimiento", FontAwesomeSolid.CALENDAR_ALT, lblFFecha), g);
        g.gridy = 6;
        ficha.add(dato("Domicilio", FontAwesomeSolid.MAP_MARKER_ALT, lblFDomicilio), g);
        g.gridy = 7;
        ficha.add(dato("Materias", FontAwesomeSolid.GRADUATION_CAP, txtFMaterias), g);

        // relleno: deja los datos arriba
        g.gridy = 9;
        g.weighty = 1;
        ficha.add(javax.swing.Box.createVerticalGlue(), g);

        JPanel acciones = accionesFicha;
        acciones.setLayout(new java.awt.GridLayout(1, 2, 10, 0));
        acciones.setOpaque(false);
        Estilos.estilizarBotonPrincipal(btnFEditar);
        Estilos.estilizarBoton(btnFBaja);
        compactar(btnFEditar, 18);
        compactar(btnFBaja, 18);
        for (JButton b : new JButton[]
        {
            btnFEditar, btnFBaja
        })
        {
            b.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(Estilos.NEGRO, 2), BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        }
        Estilos.icono(btnFEditar, FontAwesomeSolid.PENCIL_ALT, 16);
        Estilos.icono(btnFBaja, FontAwesomeSolid.TRASH, 16);
        btnFEditar.addActionListener(e -> editarSeleccionado());
        btnFBaja.addActionListener(e -> darBajaSeleccionado());
        acciones.add(btnFEditar);
        acciones.add(btnFBaja);
        acciones.setBorder(BorderFactory.createEmptyBorder(10, 20, 18, 20));

        // si la ventana es chica, los datos se desplazan y los botones siguen a la vista
        JScrollPane scrollFicha = new JScrollPane(ficha,
                JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scrollFicha.setBorder(BorderFactory.createEmptyBorder());
        scrollFicha.setOpaque(false);
        scrollFicha.getViewport().setOpaque(false);
        scrollFicha.getVerticalScrollBar().setUnitIncrement(16);
        JPanel conBotones = new JPanel(new BorderLayout());
        conBotones.setOpaque(false);
        conBotones.add(scrollFicha, BorderLayout.CENTER);
        conBotones.add(acciones, BorderLayout.SOUTH);

        // durante la edición: franja arriba de la ficha que explica para qué está ahí
        lblFichaGuardada.setOpaque(true);
        lblFichaGuardada.setBackground(Estilos.AZUL_SUAVE);
        lblFichaGuardada.setForeground(Estilos.AZUL_OSCURO);
        lblFichaGuardada.setFont(TEXTO.deriveFont(13f));
        lblFichaGuardada.setText("<html><b>ASÍ ESTÁ GUARDADO</b><br>Compáralo con lo que estás editando.</html>");
        Estilos.icono(lblFichaGuardada, FontAwesomeSolid.DATABASE, 16);
        lblFichaGuardada.setIconTextGap(10);
        lblFichaGuardada.setBorder(BorderFactory.createEmptyBorder(8, 16, 8, 12));
        lblFichaGuardada.setVisible(false);
        conBotones.add(lblFichaGuardada, BorderLayout.NORTH);

        // aviso cuando no hay alumno seleccionado
        JPanel vacia = new JPanel(new GridBagLayout());
        vacia.setOpaque(false);
        JLabel icono = new JLabel();
        icono.setForeground(new Color(0x9FB8B8));
        Estilos.icono(icono, FontAwesomeSolid.SEARCH, 38);
        JLabel titulo = new JLabel("FICHA DEL ALUMNO");
        titulo.setFont(Estilos.fuente(Font.PLAIN, 24));
        titulo.setForeground(Estilos.GRIS_TEXTO);
        JLabel texto = new JLabel("<html><div style='text-align:center;width:250px'>"
                + "Haz clic en un alumno de la tabla para ver aquí sus datos. "
                + "Después podrás <b>editarlo</b> o <b>darlo de baja</b>.</div></html>");
        texto.setFont(TEXTO.deriveFont(14f));
        texto.setForeground(Estilos.GRIS_TEXTO);
        GridBagConstraints v = new GridBagConstraints();
        v.gridx = 0;
        v.gridy = 0;
        v.insets = new Insets(0, 0, 12, 0);
        vacia.add(icono, v);
        v.gridy = 1;
        v.insets = new Insets(0, 0, 8, 0);
        vacia.add(titulo, v);
        v.gridy = 2;
        vacia.add(texto, v);

        areaFicha.setOpaque(false);
        areaFicha.add(conBotones, "datos");
        areaFicha.add(vacia, "vacia");
        areaFicha.add(crearGuia(), "guia");
        tarjeta.add(areaFicha, BorderLayout.CENTER);
        return tarjeta;
    }

    /**
     * Guía que sustituye a la ficha mientras se captura un alumno: en qué paso
     * va y qué teclas usar. Así ese espacio no queda vacío.
     */
    private JPanel crearGuia()
    {
        JPanel guia = new JPanel(new GridBagLayout());
        guia.setOpaque(false);
        guia.setBorder(BorderFactory.createEmptyBorder(20, 18, 20, 18));
        JLabel titulo = new JLabel("CÓMO VAS");
        titulo.setFont(Estilos.fuente(Font.PLAIN, 24));
        titulo.setForeground(Estilos.GRIS_TEXTO);
        Estilos.icono(titulo, FontAwesomeSolid.INFO_CIRCLE, 20);
        titulo.setIconTextGap(8);
        for (JLabel l : new JLabel[]
        {
            lblGuiaPaso1, lblGuiaPaso2, lblGuiaPaso3
        })
        {
            l.setOpaque(true);
            l.setFont(TEXTO.deriveFont(13f));
            l.setVerticalAlignment(SwingConstants.TOP);
        }
        JLabel teclas = new JLabel("<html><b>Atajos</b><br>Enter = Siguiente / Guardar<br>"
                + "Esc = salir sin guardar<br>Tab = pasar al siguiente campo</html>");
        teclas.setFont(TEXTO.deriveFont(13f));
        teclas.setForeground(Estilos.GRIS_TEXTO);
        teclas.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(0xE3EEEE)),
                BorderFactory.createEmptyBorder(10, 0, 0, 0)));

        GridBagConstraints g = new GridBagConstraints();
        g.gridx = 0;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.weightx = 1;
        g.anchor = GridBagConstraints.NORTH;
        g.gridy = 0;
        g.insets = new Insets(0, 0, 12, 0);
        guia.add(titulo, g);
        g.gridy = 1;
        g.insets = new Insets(0, 0, 8, 0);
        guia.add(lblGuiaPaso1, g);
        g.gridy = 2;
        guia.add(lblGuiaPaso2, g);
        g.gridy = 3;
        guia.add(lblGuiaPaso3, g);
        g.gridy = 4;
        g.weighty = 1;
        guia.add(javax.swing.Box.createVerticalGlue(), g);
        g.gridy = 5;
        g.weighty = 0;
        guia.add(teclas, g);
        return guia;
    }

    /**
     * Marca en la guía el paso actual (turquesa) y el terminado (palomita).
     */
    private void actualizarGuia(int paso)
    {
        pasoGuia(lblGuiaPaso1, "1", "DATOS PERSONALES",
                "Nombre, apellidos, fecha de nacimiento, sexo y correo.", paso == 1, paso > 1);
        pasoGuia(lblGuiaPaso2, "2", "DOMICILIO",
                "Calle con número y código postal.", paso == 2, paso > 2);
        pasoGuia(lblGuiaPaso3, "3", "DATOS ACADÉMICOS",
                "Carrera, semestre, promedio y materias. El No. de control se asigna solo.", paso == 3, false);
    }

    private void pasoGuia(JLabel l, String n, String titulo, String desc, boolean actual, boolean hecho)
    {
        String color = actual ? "#08292D" : (hecho ? "#1F7A86" : "#7D9999");
        String marca = hecho ? "&#10003;" : n;
        l.setText("<html><table cellpadding=0 cellspacing=0><tr><td valign=top width=26>"
                + "<font size=5 color='" + color + "'><b>" + marca + "</b></font></td><td>"
                + "<font size=4 color='" + color + "'><b>" + titulo + "</b></font><br>"
                + "<font color='#4D6A6A'>" + desc + "</font></td></tr></table></html>");
        l.setBackground(actual ? Estilos.HOVER_SUAVE : Estilos.CREMA_CLARO);
        l.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 4, 0, 0, actual ? Estilos.NARANJA : Estilos.CREMA_CLARO),
                BorderFactory.createEmptyBorder(8, 10, 8, 8)));
    }

    /**
     * Un dato de la ficha: título pequeño con ícono arriba y el valor abajo.
     */
    private JPanel dato(String nombre, org.kordamp.ikonli.Ikon icono, JComponent valor)
    {
        JPanel p = new JPanel(new BorderLayout(0, 3));
        p.setOpaque(false);
        JLabel l = new JLabel(nombre.toUpperCase());
        l.setFont(Estilos.fuente(Font.PLAIN, 16));
        l.setForeground(Estilos.GRIS_TEXTO);
        Estilos.icono(l, icono, 13);
        l.setIconTextGap(6);
        p.add(l, BorderLayout.NORTH);
        if (valor instanceof JLabel)
        {
            valor.setFont(TEXTO);
            valor.setForeground(Estilos.NEGRO);
        }
        p.add(valor, BorderLayout.CENTER);
        return p;
    }

    /**
     * Atajos de teclado: Ctrl+N nuevo, Enter editar, Supr dar de baja, Ctrl+F
     * buscar.
     */
    private void configurarAtajos()
    {
        JComponent r = getRootPane();
        atajo(r, KeyStroke.getKeyStroke(KeyEvent.VK_N, KeyEvent.CTRL_DOWN_MASK), "nuevo", this::nuevoAlumno);
        atajo(r, KeyStroke.getKeyStroke(KeyEvent.VK_F, KeyEvent.CTRL_DOWN_MASK), "buscar", txtBuscar::requestFocusInWindow);
        // Enter y Supr solo cuando la tabla tiene el foco (para no estorbar al escribir)
        tabla.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "editar");
        tabla.getActionMap().put("editar", accion(this::editarSeleccionado));
        tabla.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke(KeyEvent.VK_DELETE, 0), "baja");
        tabla.getActionMap().put("baja", accion(this::darBajaSeleccionado));
        // Flecha abajo desde el buscador baja a la tabla
        txtBuscar.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_DOWN, 0), "aTabla");
        txtBuscar.getActionMap().put("aTabla", accion(() ->
                {
                    tabla.requestFocusInWindow();
                    if (tabla.getRowCount() > 0 && tabla.getSelectedRow() < 0)
                    {
                        tabla.setRowSelectionInterval(0, 0);
                    }
        }));
    }

    // ==================================================================
    // DATOS
    // ==================================================================
    /**
     * Lee catálogos y alumnos de la base de datos EN OTRO HILO (SwingWorker).
     * Mientras tanto se ve "Cargando..." y la ventana no se congela. Si falla,
     * se muestra el motivo y un botón "Reintentar".
     */
    private void cargarDatosIniciales()
    {
        datosListos = false;
        bloquearMientrasCarga(true);
        mostrarCargando("Leyendo carreras, materias y alumnos de la base de datos...");
        lblContador.setText("Conectando con la base de datos...");

        SwingWorker<Object[], Void> worker = new SwingWorker<>()
        {
            @Override
            protected Object[] doInBackground() throws AppException
            {
                log.debug("doInBackground corre en el hilo: {}", Thread.currentThread().getName());
                List<ItemCatalogo> listaCarreras = catalogo.obtenerCarreras();
                // el primer elemento es el texto "Seleccione una carrera"
                listaCarreras = new ArrayList<>(listaCarreras.subList(Math.min(1, listaCarreras.size()),
                        listaCarreras.size()));
                return new Object[]
                {
                    listaCarreras, catalogo.obtenerMaterias(), catalogo.obtenerSexos(),
                    controllerAdministracion.consultarAlumnos()
                };
            }

            @Override
            @SuppressWarnings("unchecked")
            protected void done()
            {
                log.debug("done corre en el hilo: {}", Thread.currentThread().getName());
                try
                {
                    Object[] r = get();
                    carreras = (List<ItemCatalogo>) r[0];
                    materiasCatalogo = (List<ItemCatalogo>) r[1];
                    sexos = (List<Sexo>) r[2];
                    todos = (List<Alumno>) r[3];
                    actualizarAvisoBase();
                    datosListos = true;
                    llenarComboCarreras();
                    bloquearMientrasCarga(false);
                    actualizarComboMaterias();
                    aplicarFiltros();
                    txtBuscar.requestFocusInWindow();
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    log.error("Error al cargar los datos", e);
                    bloquearMientrasCarga(false);
                    mostrarErrorCarga(mensajeDe(e));
                }
            }
        };
        worker.execute();
    }

    /**
     * Vuelve a leer los alumnos (en otro hilo) y deja seleccionado el alumno
     * indicado (o ninguno). Se usa después de dar de alta, editar o dar de baja.
     */
    private void recargar(String noControlSeleccionar)
    {
        lblContador.setText("Actualizando la lista...");
        SwingWorker<List<Alumno>, Void> worker = new SwingWorker<>()
        {
            @Override
            protected List<Alumno> doInBackground() throws AppException
            {
                return controllerAdministracion.consultarAlumnos();
            }

            @Override
            protected void done()
            {
                try
                {
                    todos = get();
                    actualizarAvisoBase();
                    actualizarComboMaterias();
                    aplicarFiltros();
                    if (noControlSeleccionar != null && !modoFormularioActivo)
                    {
                        mostrarAlumno(noControlSeleccionar);
                    }
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    log.error("Error al recargar alumnos", e);
                    error("No se pudo actualizar la lista", mensajeDe(e));
                }
            }
        };
        worker.execute();
    }

    private void llenarComboCarreras()
    {
        cargando = true;
        DefaultComboBoxModel<String> mCarreras = new DefaultComboBoxModel<>();
        mCarreras.addElement(TODAS);
        for (ItemCatalogo c : carreras)
        {
            mCarreras.addElement(c.getNombre());
        }
        cmbCarrera.setModel(mCarreras);
        cargando = false;
    }

    /** Materias del catálogo + las que tengan los alumnos (por si alguna se desactivó). */
    private void actualizarComboMaterias()
    {
        cargando = true;
        Object materiaPrevia = cmbMateria.getSelectedItem();
        TreeSet<String> materias = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (ItemCatalogo m : materiasCatalogo)
        {
            materias.add(m.getNombre());
        }
        for (Alumno a : todos)
        {
            materias.addAll(nombresMaterias(a.getMaterias()));
        }
        DefaultComboBoxModel<String> mMaterias = new DefaultComboBoxModel<>();
        mMaterias.addElement(TODAS);
        for (String m : materias)
        {
            mMaterias.addElement(m);
        }
        cmbMateria.setModel(mMaterias);
        if (materiaPrevia != null && materias.contains(materiaPrevia.toString()))
        {
            cmbMateria.setSelectedItem(materiaPrevia);
        } else
        {
            cmbMateria.setSelectedItem(TODAS);
        }
        cargando = false;
    }

    /**
     * Mientras se lee la base solo se pone el cursor de espera. Los botones
     * siguen activos: si se pulsan antes de tiempo, explican que hay que
     * esperar (ver datosDisponibles()).
     */
    private void bloquearMientrasCarga(boolean b)
    {
        setCursor(b ? java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR) : null);
    }

    /** Mensaje entendible de un error que ocurrió dentro de un SwingWorker. */
    private static String mensajeDe(ExecutionException e)
    {
        Throwable causa = e.getCause();
        return (causa instanceof AppException) ? causa.getMessage()
                : "Ocurrió un error inesperado. Intenta de nuevo.";
    }

    private void aplicarFiltros()
    {
        if (cargando || !datosListos)
        {
            return;
        }

        // con el formulario abierto todo lo demás está bloqueado: no se toca la vista
        if (modoFormularioActivo)
        {
            return;
        }
        String texto = txtBuscar.getText().trim().toLowerCase();

        String noControlPrevio = seleccionado() != null ? seleccionado().getNo_control() : null;

        String carrera = String.valueOf(cmbCarrera.getSelectedItem());
        String materia = String.valueOf(cmbMateria.getSelectedItem());

        // "Todas" (o nada elegido) = sin filtro: al abrir se ve la lista completa
        boolean hayCarrera = !TODAS.equals(carrera) && !carrera.isEmpty() && !"null".equals(carrera);
        boolean hayMateria = !TODAS.equals(materia) && !materia.isEmpty() && !"null".equals(materia);

        double min = ((Number) spMin.getValue()).doubleValue();
        double max = ((Number) spMax.getValue()).doubleValue();
        if (min > max)
        {
            double t = min;
            min = max;
            max = t;
        }

        visibles.clear();
        modelo.setRowCount(0);
        for (Alumno a : todos)
        {
            boolean coincideTexto = texto.isEmpty()
                    || texto(a.getNombre()).toLowerCase().contains(texto)
                    || texto(a.getNo_control()).toLowerCase().contains(texto)
                    || texto(a.getCorreo()).toLowerCase().contains(texto);
            boolean coincideCarrera = !hayCarrera
                    || texto(a.getCarerra()).equalsIgnoreCase(carrera);
            boolean coincideMateria = !hayMateria
                    || nombresMaterias(a.getMaterias()).contains(materia);
            boolean enRango = a.getPromedio() >= min && a.getPromedio() <= max;

            if (coincideTexto && coincideCarrera && coincideMateria && enRango)
            {
                visibles.add(a);
                modelo.addRow(new Object[]
                {
                    a.getNo_control(), a.getNombre(), texto(a.getCarerra()), a.getSemestre(), a.getPromedio()
                });
            }
        }

        if (noControlPrevio != null)
        {
            seleccionarPorNoControl(noControlPrevio);
        }
        if (seleccionado() == null)
        {
            mostrarFicha(null);
        }

        // tabla o aviso, según haya algo que mostrar
        if (modoFormularioActivo)
        {
            ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "formulario");
        } else if (todos.isEmpty())
        {
            mostrarAviso(true);
        } else if (visibles.isEmpty())
        {
            mostrarAviso(false);
        } else
        {
            ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "tabla");
        }
        lblContador.setText(todos.isEmpty()
                ? "0 alumnos registrados"
                : "Mostrando " + visibles.size() + " de " + todos.size() + " alumnos"
                + "   ·   Doble clic o Enter para editar   ·   Supr para dar de baja");
    }

    private void limpiarFiltros()
    {
        cargando = true;
        txtBuscar.setText("");
        cmbCarrera.setSelectedIndex(0);
        cmbMateria.setSelectedIndex(0);
        spMin.setValue(0.0);
        spMax.setValue(10.0);
        cargando = false;
        aplicarFiltros();
        txtBuscar.requestFocusInWindow();
    }

    /**
     * Alumno de la fila seleccionada (tomando en cuenta el orden de la tabla).
     */
    private Alumno seleccionado()
    {
        int fila = tabla.getSelectedRow();
        if (fila < 0)
        {
            return null;
        }
        int filaModelo = tabla.convertRowIndexToModel(fila);
        return filaModelo < visibles.size() ? visibles.get(filaModelo) : null;
    }

    private void seleccionarPorNoControl(String noControl)
    {
        for (int i = 0; i < visibles.size(); i++)
        {
            if (visibles.get(i).getNo_control().equals(noControl))
            {
                int fila = tabla.convertRowIndexToView(i);
                tabla.setRowSelectionInterval(fila, fila);
                tabla.scrollRectToVisible(tabla.getCellRect(fila, 0, true));
                return;
            }
        }
        tabla.clearSelection();
    }

    private void mostrarFicha(Alumno a)
    {
        boolean hay = a != null;

        java.awt.CardLayout cl = (java.awt.CardLayout) areaFicha.getLayout();
        if (!hay)
        {
            cl.show(areaFicha, "vacia");
            return;
        }
        cl.show(areaFicha, "datos");
        // <html> permite que un nombre largo baje de renglón en vez de cortarse
        lblFNombre.setText("<html>" + texto(a.getNombre()) + "</html>");
        lblFControl.setText("No. de control " + texto(a.getNo_control()));
        // <html> deja que una carrera larga baje de renglón en vez de cortarse
        lblFCarrera.setText("<html>" + texto(a.getCarerra()) + "</html>");
        lblFCorreo.setText(texto(a.getCorreo()));
        lblFCorreo.setToolTipText(texto(a.getCorreo()));
        lblFFecha.setText(a.getFechaNaciomiento() == null ? "Sin registrar (usa Editar para agregarla)"
                : FORMATO_FECHA.format(a.getFechaNaciomiento()) + "   (" + edad(a.getFechaNaciomiento()) + " años)");
        lblFSexo.setText(a.getSexo() == null ? "-" : texto(a.getSexo()));
        lblFSemestre.setText(a.getSemestre() > 0 ? a.getSemestre() + "° semestre" : "Sin registrar");
        lblFDomicilio.setText(a.getDomicilio() == null ? "Sin domicilio registrado"
                : "<html>" + texto(a.getDomicilio().getCalle()) + "<br>C.P. "
                + texto(a.getDomicilio().getCodigoPostal()) + "</html>");
        String estatus = texto(a.getEstatus()).isEmpty() ? "ACTIVO" : texto(a.getEstatus());
        boolean activo = "ACTIVO".equalsIgnoreCase(estatus);
        lblFEstatus.setText(" " + estatus + " ");
        lblFEstatus.setBackground(activo ? new Color(0xE3F4EA) : Estilos.AZUL_SUAVE);
        lblFEstatus.setForeground(activo ? new Color(0x14532D) : Estilos.AZUL_OSCURO);
        lblFEstatus.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(activo ? new Color(0x1D7A3A) : Estilos.AZUL, 1),
                BorderFactory.createEmptyBorder(1, 4, 1, 4)));
        lblFPromedio.setText(FormAlumno.formatoPromedio(a.getPromedio()));
        List<String> ms = nombresMaterias(a.getMaterias());
        txtFMaterias.setText(ms.isEmpty() ? "Sin materias asignadas" : String.join("\n", ms));
        txtFMaterias.setCaretPosition(0);
    }

    // ==================================================================
    // ACCIONES (ALTA, EDICIÓN, BAJA, PDF)
    // ==================================================================
    private void nuevoAlumno()
    {
        if (modoFormularioActivo)
        {
            formularioActual.enfocar(); // ya hay un formulario abierto: solo se lleva el cursor ahí
            return;
        }
        if (!datosDisponibles()) // explica que falta cargar / reintentar
        {
            return;
        }
        if (!baseListaParaGuardar("registrar alumnos"))
        {
            return;
        }
        alumnoAMostrar = null;
        PnlAlumno pnl = new PnlAlumno(
                controllerAdministracion,
                carreras,
                materiasCatalogo,
                sexos,
                guardado ->
                {
                    if (guardado != null)
                    {
                        // entra a la lista de inmediato (así se puede mostrar en cuanto se cierre el
                        // formulario) y además se relee la base en otro hilo para quedar al día
                        alumnoAMostrar = guardado.getNo_control();
                        avisoAlCerrar = "Alumno registrado con No. de control " + guardado.getNo_control();
                        todos.add(guardado);
                        recargar(null);
                    } else
                    {
                        // Cancelar / Cerrar o tecla Esc: regresa a la vista de alumnos
                        mostrarVistaAlumnos();
                    }
                }
        );

        abrirFormulario(pnl);
        // el panel derecho muestra la guía de pasos en lugar de la ficha vacía
        pnl.setAlCambiarPaso(this::actualizarGuia);
        ((java.awt.CardLayout) areaFicha.getLayout()).show(areaFicha, "guia");
        bloquear("Capturando un alumno nuevo");
        pnl.enfocar();
    }

    /** Pone el formulario (alta o edición) en el lugar de la tabla. */
    private void abrirFormulario(JPanel pnl)
    {
        modoFormularioActivo = true;
        formularioActual = (FormularioIncrustado) pnl;
        pnlContenedorFormulario.removeAll();
        pnlContenedorFormulario.add(pnl, BorderLayout.CENTER);
        pnlContenedorFormulario.revalidate();
        pnlContenedorFormulario.repaint();
        ((java.awt.CardLayout) areaTabla.getLayout()).show(areaTabla, "formulario");
    }

    private void mostrarVistaAlumnos()
    {
        modoFormularioActivo = false;
        formularioActual = null;
        bloquear(null);
        pnlContenedorFormulario.removeAll();
        pnlContenedorFormulario.revalidate();
        pnlContenedorFormulario.repaint();
        // la ficha vuelve a su modo normal (con Editar / Dar de baja)
        lblFichaGuardada.setVisible(false);
        accionesFicha.setVisible(true);
        aplicarFiltros();
        if (alumnoAMostrar != null)
        {
            // al cerrar se ve (y queda seleccionado) el alumno que se registró o editó
            mostrarAlumno(alumnoAMostrar);
            if (avisoAlCerrar != null)
            {
                avisar(avisoAlCerrar);
            }
        }
        alumnoAMostrar = null;
        avisoAlCerrar = null;
    }

    /**
     * Selecciona al alumno en la tabla; si los filtros lo esconden, primero
     * los quita para que el usuario lo vea.
     */
    private void mostrarAlumno(String noControl)
    {
        seleccionarPorNoControl(noControl);
        if (seleccionado() == null)
        {
            cargando = true;
            txtBuscar.setText("");
            cmbMateria.setSelectedIndex(0);
            spMin.setValue(0.0);
            spMax.setValue(10.0);
            cmbCarrera.setSelectedItem(TODAS);
            cargando = false;
            aplicarFiltros();
            seleccionarPorNoControl(noControl);
        }
        tabla.requestFocusInWindow();
    }

    private void editarSeleccionado()
    {
        if (modoFormularioActivo)
        {
            return;
        }
        Alumno a = alumnoElegido("editar");
        if (a == null || !baseListaParaGuardar("editar alumnos"))
        {
            return;
        }
        alumnoAMostrar = a.getNo_control(); // al cerrar (guarde o no) vuelve a quedar seleccionado
        avisoAlCerrar = null;
        PnlEdicion pnl = new PnlEdicion(controllerAdministracion, carreras, materiasCatalogo, sexos, a,
                guardado ->
                {
                    if (guardado != null)
                    {
                        // se reemplaza en la lista de inmediato y se relee la base en otro hilo
                        for (int i = 0; i < todos.size(); i++)
                        {
                            if (todos.get(i).getNo_control().equals(guardado.getNo_control()))
                            {
                                todos.set(i, guardado);
                            }
                        }
                        avisoAlCerrar = "Cambios guardados: " + guardado.getNombre();
                        recargar(null);
                    }
                    mostrarVistaAlumnos();
                });
        abrirFormulario(pnl);
        // a la derecha queda la ficha con los datos GUARDADOS, para comparar
        mostrarFicha(a);
        accionesFicha.setVisible(false);
        lblFichaGuardada.setVisible(true);
        bloquear("Editando a " + a.getNombre());
        pnl.enfocar();
    }

    private void darBajaSeleccionado()
    {
        if (modoFormularioActivo || trabajando)
        {
            return;
        }
        Alumno a = alumnoElegido("dar de baja");
        if (a == null)
        {
            return;
        }
        Object[] opciones =
        {
            "Sí, dar de baja", "No, cancelar"
        };
        int r = JOptionPane.showOptionDialog(this,
                "¿Dar de baja a " + a.getNombre() + "?\n"
                + "No. de control: " + a.getNo_control() + "\n\n"
                + "Ya no aparecerá en la lista, pero sus datos se conservan en la base de datos.",
                "Confirmar baja", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE,
                null, opciones, opciones[1]); // "No, cancelar" queda como opción por defecto
        if (r != 0)
        {
            return;
        }

        int filaAnterior = tabla.getSelectedRow();
        trabajando = true;
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));
        lblContador.setText("Dando de baja a " + a.getNombre() + "...");

        // el UPDATE va a la base de datos: en otro hilo
        SwingWorker<Boolean, Void> worker = new SwingWorker<>()
        {
            @Override
            protected Boolean doInBackground() throws AppException
            {
                return controllerAdministracion.darBajaAlumno(a);
            }

            @Override
            protected void done()
            {
                setCursor(null);
                trabajando = false;
                try
                {
                    if (get())
                    {
                        log.info("Alumno con No. Control {} dado de baja", a.getNo_control());
                        todos.removeIf(x -> x.getNo_control().equals(a.getNo_control()));
                        aplicarFiltros();
                        avisar("Se dio de baja a " + a.getNombre());
                        // seleccionar el siguiente alumno para seguir trabajando sin tocar el mouse
                        if (tabla.getRowCount() > 0)
                        {
                            int fila = Math.min(Math.max(filaAnterior, 0), tabla.getRowCount() - 1);
                            tabla.setRowSelectionInterval(fila, fila);
                        }
                        tabla.requestFocusInWindow();
                    } else
                    {
                        error("No se pudo dar de baja", "El alumno ya no existe o ya estaba dado de baja.");
                        recargar(null);
                    }
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    log.error("Error al dar de baja", e);
                    error("No se pudo dar de baja", mensajeDe(e));
                    aplicarFiltros();
                }
            }
        };
        worker.execute();
    }

    private void generarReportePdf()
    {
        if (trabajando || !datosDisponibles())
        {
            return;
        }
        if (visibles.isEmpty())
        {
            JOptionPane.showMessageDialog(this, todos.isEmpty()
                    ? "Todavía no hay alumnos registrados, así que el reporte saldría vacío.\n"
                    + "Usa «Nuevo alumno» para agregar el primero."
                    : "Ningún alumno coincide con la búsqueda o los filtros, así que el reporte saldría vacío.\n"
                    + "Pulsa «Limpiar» para ver a todos.",
                    "Reporte PDF", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        // el PDF sale en el mismo orden en que se ve la tabla
        List<Alumno> enOrden = new ArrayList<>();
        for (int i = 0; i < tabla.getRowCount(); i++)
        {
            enOrden.add(visibles.get(tabla.convertRowIndexToModel(i)));
        }
        String filtros = descripcionFiltros();

        trabajando = true;
        btnPdf.setText("Generando...");
        setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.WAIT_CURSOR));

        // escribir el archivo puede tardar: en otro hilo
        SwingWorker<java.io.File, Void> worker = new SwingWorker<>()
        {
            @Override
            protected java.io.File doInBackground() throws Exception
            {
                return Pdf.generarPdf(enOrden, filtros);
            }

            @Override
            protected void done()
            {
                setCursor(null);
                trabajando = false;
                btnPdf.setText("Reporte PDF");
                try
                {
                    java.io.File archivo = get();
                    log.info("PDF generado en {}", archivo.getAbsolutePath());
                    Object[] opciones =
                    {
                        "Abrir el PDF", "Cerrar"
                    };
                    int r = JOptionPane.showOptionDialog(VtnAdministrador.this,
                            "El reporte con " + enOrden.size() + " alumno(s) se guardó en:\n"
                            + archivo.getAbsolutePath(),
                            "Reporte PDF listo", JOptionPane.YES_NO_OPTION, JOptionPane.INFORMATION_MESSAGE,
                            null, opciones, opciones[0]);
                    if (r == 0)
                    {
                        abrirArchivo(archivo);
                    }
                } catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException e)
                {
                    log.error("Error al generar el PDF", e);
                    error("No se pudo generar el PDF", "Revisa que el archivo no esté abierto en otro "
                            + "programa e intenta de nuevo.\n\nDetalle: " + e.getCause().getMessage());
                }
            }
        };
        worker.execute();
    }

    /** Texto con los filtros activos (va en el encabezado del PDF). */
    private String descripcionFiltros()
    {
        List<String> f = new ArrayList<>();
        String carrera = texto(cmbCarrera.getSelectedItem());
        String materia = texto(cmbMateria.getSelectedItem());
        if (!txtBuscar.getText().isBlank())
        {
            f.add("búsqueda \"" + txtBuscar.getText().trim() + "\"");
        }
        if (!carrera.isEmpty() && !TODAS.equals(carrera))
        {
            f.add("carrera " + carrera);
        }
        if (!materia.isEmpty() && !TODAS.equals(materia))
        {
            f.add("materia " + materia);
        }
        double min = ((Number) spMin.getValue()).doubleValue(), max = ((Number) spMax.getValue()).doubleValue();
        if (min > 0 || max < 10)
        {
            f.add(String.format(Locale.US, "promedio de %.1f a %.1f", Math.min(min, max), Math.max(min, max)));
        }
        return f.isEmpty() ? "Todos los alumnos" : "Filtros: " + String.join(", ", f);
    }

    private void abrirArchivo(java.io.File archivo)
    {
        try
        {
            if (java.awt.Desktop.isDesktopSupported())
            {
                java.awt.Desktop.getDesktop().open(archivo);
                return;
            }
        } catch (java.io.IOException | RuntimeException e)
        {
            log.warn("No se pudo abrir el PDF", e);
        }
        JOptionPane.showMessageDialog(this, "No se pudo abrir automáticamente.\nBúscalo en:\n"
                + archivo.getAbsolutePath(), "Reporte PDF", JOptionPane.INFORMATION_MESSAGE);
    }

    /** Mensaje verde breve en la esquina inferior derecha (se borra solo). */
    private void avisar(String texto)
    {
        lblEstado.setText(texto);
        Estilos.icono(lblEstado, FontAwesomeSolid.CHECK_CIRCLE, 14);
        if (timerEstado != null)
        {
            timerEstado.stop();
        }
        timerEstado = new javax.swing.Timer(6000, e ->
        {
            lblEstado.setText("");
            lblEstado.setIcon(null);
        });
        timerEstado.setRepeats(false);
        timerEstado.start();
    }

    private static int edad(java.util.Date nacimiento)
    {
        java.time.LocalDate n = new java.sql.Date(nacimiento.getTime()).toLocalDate();
        return java.time.Period.between(n, java.time.LocalDate.now()).getYears();
    }

    private void regresar()
    {
        if (modoFormularioActivo)
        {
            return;
        }
        new VtnHome(controllerAdministracion).setVisible(true);
        dispose();
    }

    static final Font TEXTO = new Font("Segoe UI", Font.PLAIN, 15);

    static void compactar(JButton b, int tam)
    {
        b.setFont(Estilos.fuente(Font.PLAIN, tam));
        b.setIconTextGap(8);
        b.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Estilos.NEGRO, 2),
                BorderFactory.createEmptyBorder(5, 14, 5, 14)));
    }

    /**
     * Panel que se ajusta al ancho visible: así los textos largos de la ficha
     * bajan de renglón y solo se desplaza hacia abajo si no cabe.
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
            // si sobra alto, ocupa todo (los botones quedan abajo); si falta, se desplaza
            return getParent() != null && getParent().getHeight() > getPreferredSize().height;
        }
    }

    /**
     * Línea vertical para separar grupos de botones en la barra superior.
     */
    private static JComponent separadorVertical()
    {
        JPanel sep = new JPanel();
        sep.setBackground(new Color(0x2E5A60));
        sep.setPreferredSize(new Dimension(2, 30));
        JPanel envoltura = new JPanel(new FlowLayout(FlowLayout.CENTER, 6, 4));
        envoltura.setOpaque(false);
        envoltura.add(sep);
        return envoltura;
    }

    /**
     * Celda de la tabla con espacio a los lados y renglones alternados. El
     * semestre va centrado ("3°") y el promedio a la derecha, con 2 decimales
     * y en negritas (en rojo si es reprobatorio, menor a 7).
     */
    private static class CeldaTabla extends DefaultTableCellRenderer
    {

        static final int TEXTO = 0, SEMESTRE = 1, PROMEDIO = 2;
        private static final Color ALTERNO = new Color(0xF4F9FA);
        private static final Color REPROBADO = new Color(0xB42318);
        private final int tipo;

        CeldaTabla(int tipo)
        {
            this.tipo = tipo;
            setHorizontalAlignment(tipo == PROMEDIO ? SwingConstants.RIGHT
                    : (tipo == SEMESTRE ? SwingConstants.CENTER : SwingConstants.LEFT));
        }

        @Override
        public java.awt.Component getTableCellRendererComponent(JTable t, Object valor,
                boolean sel, boolean foco, int fila, int col)
        {
            super.getTableCellRendererComponent(t, valor, sel, false, fila, col);
            setBorder(BorderFactory.createEmptyBorder(0, 14, 0, 14));
            setFont(tipo == PROMEDIO ? VtnAdministrador.TEXTO.deriveFont(Font.BOLD) : VtnAdministrador.TEXTO);
            if (tipo == PROMEDIO)
            {
                setText(valor instanceof Double ? String.format(Locale.US, "%.2f", (Double) valor) : "");
            } else if (tipo == SEMESTRE)
            {
                setText(valor instanceof Integer && (Integer) valor > 0 ? valor + "°" : "");
            }
            // si el texto no cabe, al dejar el mouse encima se ve completo
            setToolTipText(tipo == TEXTO && valor != null ? valor.toString() : null);
            if (!sel)
            {
                setBackground(fila % 2 == 0 ? Color.WHITE : ALTERNO);
                boolean rojo = tipo == PROMEDIO && valor instanceof Double && (Double) valor < 7;
                setForeground(!t.isEnabled() ? Estilos.GRIS_TEXTO : (rojo ? REPROBADO : Estilos.NEGRO));
            }
            return this;
        }
    }

    /**
     * Etiqueta con el estilo del proyecto (azul oscuro, fuente de títulos).
     */
    static JLabel etiqueta(String texto)
    {
        JLabel l = new JLabel(texto);
        Estilos.estilizarEtiqueta(l);
        return l;
    }

    /**
     * Campo de texto que muestra una ayuda gris mientras está vacío.
     */
    static JTextField campoTexto(String ayuda, int columnas)
    {
        return new JTextField(columnas)
        {
            @Override
            protected void paintComponent(java.awt.Graphics g)
            {
                super.paintComponent(g);
                if (getText().isEmpty() && !isFocusOwner() && isEditable())
                {
                    java.awt.Graphics2D g2 = (java.awt.Graphics2D) g.create();
                    g2.setRenderingHint(java.awt.RenderingHints.KEY_TEXT_ANTIALIASING,
                            java.awt.RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g2.setColor(Estilos.GRIS_TEXTO);
                    g2.setFont(getFont().deriveFont(Font.ITALIC));
                    Insets in = getInsets();
                    int y = (getHeight() - g2.getFontMetrics().getHeight()) / 2 + g2.getFontMetrics().getAscent();
                    g2.drawString(ayuda, in.left, y);
                    g2.dispose();
                }
            }

            
            {
                // repintar al entrar/salir para mostrar u ocultar la ayuda
                addFocusListener(new java.awt.event.FocusAdapter()
                {
                    @Override
                    public void focusGained(java.awt.event.FocusEvent e)
                    {
                        repaint();
                    }

                    @Override
                    public void focusLost(java.awt.event.FocusEvent e)
                    {
                        repaint();
                    }
                });
            }
        };
    }

    static void atajo(JComponent c, KeyStroke tecla, String nombre, Runnable r)
    {
        c.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(tecla, nombre);
        c.getActionMap().put(nombre, accion(r));
    }

    static AbstractAction accion(Runnable r)
    {
        return new AbstractAction()
        {
            @Override
            public void actionPerformed(java.awt.event.ActionEvent e)
            {
                r.run();
            }
        };
    }

    /**
     * Texto seguro de cualquier objeto (evita "null").
     */
    static String texto(Object o)
    {
        return o == null ? "" : o.toString().trim();
    }

    static List<String> nombresMaterias(List<ItemCatalogo> materias)
    {
        List<String> nombres = new ArrayList<>();
        if (materias != null)
        {
            for (ItemCatalogo m : materias)
            {
                if (m != null && m.getNombre() != null)
                {
                    nombres.add(m.getNombre());
                }
            }
        }
        return nombres;
    }

    private void error(String titulo, String msg)
    {
        JOptionPane.showMessageDialog(this, msg, titulo, JOptionPane.ERROR_MESSAGE);
    }
}
