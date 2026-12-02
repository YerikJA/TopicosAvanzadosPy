package views;

import com.toedter.calendar.JDateChooser;
import controller.AlumnoController;
import estilos.Estilos;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.KeyEvent;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import java.util.function.Consumer;
import javax.swing.SwingUtilities;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import model.Alumno;
import model.ItemCatalogo;
import org.kordamp.ikonli.fontawesome5.FontAwesomeSolid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import validaciones.ValidadorAlumno;

/**
 * Formulario de ALTA o EDICIÓN de un alumno que se muestra DENTRO de la
 * ventana principal, en el panel derecho (no es ventana emergente).
 *
 * - Si "original" es null funciona como alta. - Si trae un alumno, funciona
 * como edición: el No. de control no se puede cambiar, los campos modificados
 * se marcan en ámbar y abajo se resume qué cambió.
 *
 * Al guardar o cancelar avisa a VtnAdministrador con "alTerminar" (recibe el
 * alumno guardado, o null si se canceló) para que vuelva a mostrar la ficha.
 * Enter = guardar, Esc = cancelar.
 */
public class PnlAlumno extends JPanel
{

    private static final Logger log = LoggerFactory.getLogger(PnlAlumno.class);

    private static final Color ROJO = new Color(0xB42318);
    private static final Color AMBAR = new Color(0xC27C0E);
    private static final ItemCatalogo SELECCIONE = new ItemCatalogo(0, "Seleccione una carrera");

    /**
     * Materias de respaldo si la base de datos no responde (las mismas que
     * tenía la tabla del alta anterior).
     */
    private static final String[] MATERIAS_RESPALDO =
    {
        "Top. Avan. Prog.", "Simulacion", "Metodos Numericos", "Prolog", "Arq.Computadoras."
    };

    private final AlumnoController controller;
    private final Alumno original;   // null = alta
    private final Consumer<Alumno> alTerminar; // se llama al guardar (alumno) o cancelar (null)

    // ---------- CAMPOS ----------
    private final JTextField txtNombre = VtnAdministrador.campoTexto("Ej. Luis Alberto", 16);
    private final JTextField txtApPat = VtnAdministrador.campoTexto("Ej. Estrada", 16);
    private final JTextField txtApMat = VtnAdministrador.campoTexto("Ej. Peña", 16);
    private final JDateChooser dcNacimiento = new JDateChooser();
    private final JTextField txtNoControl = VtnAdministrador.campoTexto("Solo números", 16);
    private final JComboBox<ItemCatalogo> cmbCarrera = new JComboBox<>();
    private final JTextField txtCorreo = VtnAdministrador.campoTexto("usuario@dominio.com", 16);
    private final JTextField txtPromedio = VtnAdministrador.campoTexto("Ej. 85.5", 6);
    private final List<JCheckBox> chkMaterias = new ArrayList<>();

    // mensajes de error y bordes originales por campo
    private final Map<JComponent, JLabel> errores = new LinkedHashMap<>();
    private final Map<JComponent, Border> bordes = new LinkedHashMap<>();
    private final Map<JComponent, JLabel> titulos = new LinkedHashMap<>();
    private JPanel panelMaterias;

    private int pasoActual = 1;
    private final JPanel pnlCards = new JPanel(new CardLayout());
    private final JLabel lblTitulo = new JLabel();
    private final IndicadorPasos indicador = new IndicadorPasos();
    private final JLabel lblExito = new JLabel();               // aviso verde después de guardar
    private java.util.function.IntConsumer alCambiarPaso;      // avisa a la ventana en qué paso vamos
    private static final int ALTO_CAMPO = 40;                  // misma altura para todos los campos
    private final JLabel lblResumen = new JLabel(" ");
    private final JButton btnAnterior = new JButton("Anterior");
    private final JButton btnSiguiente = new JButton("Siguiente");
    private final JButton btnRestablecer = new JButton("Restablecer");
    private final JButton btnCancelar = new JButton("Cancelar");
    private final JButton btnGuardar = new JButton();

    public PnlAlumno(AlumnoController controller, List<ItemCatalogo> carreras,
            List<ItemCatalogo> materias, Alumno original, Consumer<Alumno> alTerminar)
    {
        super(new BorderLayout());
        this.controller = controller;
        this.original = original;
        this.alTerminar = alTerminar;

        construir(carreras, materias);
        if (original != null)
        {
            llenar(original);
        }
        escucharCambios();
        actualizarResumen();
    }

    /**
     * La ventana se entera de en qué paso va el usuario (para su guía).
     */
    public void setAlCambiarPaso(java.util.function.IntConsumer accion)
    {
        this.alCambiarPaso = accion;
        accion.accept(pasoActual);
    }

    /**
     * Pone el cursor en el primer campo que se puede escribir.
     */
    public void enfocar()
    {
        if (pasoActual == 1)
        {
            txtNombre.requestFocusInWindow();
        } else
        {
            cmbCarrera.requestFocusInWindow();
        }
    }

    private void actualizarBotonPorDefecto()
    {
        if (SwingUtilities.getRootPane(this) != null)
        {
            SwingUtilities.getRootPane(this).setDefaultButton(pasoActual == 1 ? btnSiguiente : btnGuardar);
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
    private void construir(List<ItemCatalogo> carreras, List<ItemCatalogo> materias)
    {
        JPanel raiz = this;
        setBackground(Estilos.CREMA_CLARO);

        // ---- título: NUEVO ALUMNO / EDITANDO ----
        lblTitulo.setFont(Estilos.fuente(java.awt.Font.PLAIN, 28));
        lblTitulo.setForeground(Estilos.AZUL);
        lblTitulo.setText(original == null ? "NUEVO ALUMNO" : "EDITANDO · " + original.getNo_control());
        JPanel encabezado = new JPanel(new BorderLayout(0, 10));
        encabezado.setOpaque(false);
        encabezado.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 2, 0, Estilos.NEGRO),
                BorderFactory.createEmptyBorder(12, 20, 12, 20)));
        encabezado.add(lblTitulo, BorderLayout.NORTH);
        encabezado.add(indicador, BorderLayout.CENTER); // ① Datos personales —— ② Datos académicos
        raiz.add(encabezado, BorderLayout.NORTH);

        // ---- estilos del proyecto (antes de registrar los campos) ----
        for (JTextField t : new JTextField[]
        {
            txtNombre, txtApPat, txtApMat, txtNoControl, txtCorreo, txtPromedio
        })
        {
            Estilos.estilizarCampo(t);
            t.setFont(VtnAdministrador.TEXTO); // letra normal: se distinguen mayúsculas/minúsculas
        }
        Estilos.estilizarCombo(cmbCarrera);
        dcNacimiento.setDateFormatString("dd/MM/yyyy");
        Estilos.estilizarFecha(dcNacimiento);
        for (Component c : dcNacimiento.getComponents())
        {
            if (c instanceof JTextField)
            {
                c.setFont(VtnAdministrador.TEXTO); // la fuente de títulos cortaba la fecha
                ((JTextField) c).setBorder(BorderFactory.createEmptyBorder(0, 8, 0, 8));
            } else if (c instanceof JButton)
            {
                // botón del calendario dentro del borde, separado por una línea
                JButton b = (JButton) c;
                b.setBorder(BorderFactory.createMatteBorder(0, 2, 0, 0, Estilos.NEGRO));
                b.setPreferredSize(new Dimension(36, 36));
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            }
        }
        // todos los campos con la misma altura: la fecha ya no se ve cortada
        for (JComponent c : new JComponent[]
        {
            txtNombre, txtApPat, txtApMat, txtNoControl, txtCorreo, txtPromedio, cmbCarrera, dcNacimiento
        })
        {
            c.setPreferredSize(new Dimension(200, ALTO_CAMPO));
            c.setMinimumSize(new Dimension(120, ALTO_CAMPO));
        }

        // ==========================================
        // PASO 1: DATOS PERSONALES (sin scroll)
        // ==========================================
        JPanel pnlPersonales = new JPanel(new GridBagLayout());
        pnlPersonales.setOpaque(false);
        pnlPersonales.setBorder(BorderFactory.createEmptyBorder(18, 22, 8, 22));
        GridBagConstraints g1 = new GridBagConstraints();
        g1.fill = GridBagConstraints.HORIZONTAL;
        g1.anchor = GridBagConstraints.NORTHWEST;
        g1.weightx = 1;

        // (el indicador de pasos ya dice "Datos personales": sin barra repetida)
        g1.gridx = 0;
        g1.gridy = 0;
        g1.gridwidth = 2;
        g1.insets = new Insets(0, 0, 12, 0);
        pnlPersonales.add(lblExito, g1); // aviso verde tras registrar (oculto al inicio)
        g1.gridwidth = 1;
        campo(pnlPersonales, g1, 1, 0, 2, "Nombre(s)", txtNombre);
        campo(pnlPersonales, g1, 2, 0, 1, "Apellido paterno", txtApPat);
        campo(pnlPersonales, g1, 2, 1, 1, "Apellido materno", txtApMat);
        campo(pnlPersonales, g1, 3, 0, 1, "Fecha de nacimiento", dcNacimiento);

        g1.gridx = 0;
        g1.gridy = 4;
        g1.weighty = 1;
        pnlPersonales.add(javax.swing.Box.createVerticalGlue(), g1);

        // ==========================================
        // PASO 2: DATOS ACADÉMICOS (sin scroll)
        // ==========================================
        JPanel pnlAcademicos = new JPanel(new GridBagLayout());
        pnlAcademicos.setOpaque(false);
        pnlAcademicos.setBorder(BorderFactory.createEmptyBorder(18, 22, 8, 22));
        GridBagConstraints g2 = new GridBagConstraints();
        g2.fill = GridBagConstraints.HORIZONTAL;
        g2.anchor = GridBagConstraints.NORTHWEST;
        g2.weightx = 1;

        // el No. de control es un dato escolar: va con los datos académicos
        campo(pnlAcademicos, g2, 0, 0, 1, "No. de control", txtNoControl);
        campo(pnlAcademicos, g2, 0, 1, 1, "Promedio (0 a 100)", txtPromedio);
        campo(pnlAcademicos, g2, 1, 0, 1, "Carrera", cmbCarrera);
        campo(pnlAcademicos, g2, 1, 1, 1, "Correo", txtCorreo);

        // materias: casillas en 2 columnas
        panelMaterias = new JPanel(new GridLayout(0, 2, 10, 4));
        panelMaterias.setBackground(Estilos.CREMA_CLARO);
        panelMaterias.setOpaque(true);
        panelMaterias.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));
        List<ItemCatalogo> lista = materias;
        if (lista == null || lista.isEmpty())
        {
            lista = new ArrayList<>();
            for (int i = 0; i < MATERIAS_RESPALDO.length; i++)
            {
                lista.add(new ItemCatalogo(-(i + 1), MATERIAS_RESPALDO[i]));
            }
        }
        for (ItemCatalogo m : lista)
        {
            agregarCasilla(m);
        }
        // las casillas se acomodan arriba (sin hueco en blanco encima)
        JPanel arribaMaterias = new JPanel(new BorderLayout());
        arribaMaterias.setBackground(Estilos.CREMA_CLARO);
        arribaMaterias.add(panelMaterias, BorderLayout.NORTH);
        JScrollPane spMaterias = new JScrollPane(arribaMaterias);
        Estilos.estilizarScroll(spMaterias);
        spMaterias.setPreferredSize(new Dimension(0, 110));
        spMaterias.getVerticalScrollBar().setUnitIncrement(16);
        campo(pnlAcademicos, g2, 2, 0, 2, "Materias que cursa", spMaterias);

        g2.gridx = 0;
        g2.gridy = 3;
        g2.weighty = 1;
        pnlAcademicos.add(javax.swing.Box.createVerticalGlue(), g2);

        // ---- aviso verde de "registrado" (en lugar de una ventanita) ----
        lblExito.setOpaque(true);
        lblExito.setBackground(new java.awt.Color(0xE3F4EA));
        lblExito.setForeground(new java.awt.Color(0x14532D));
        lblExito.setFont(VtnAdministrador.TEXTO.deriveFont(14f));
        lblExito.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new java.awt.Color(0x1D7A3A), 2),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)));
        Estilos.icono(lblExito, FontAwesomeSolid.CHECK_CIRCLE, 18);
        lblExito.setIconTextGap(10);
        lblExito.setVisible(false);
        // se oculta en cuanto el usuario empieza a capturar al siguiente alumno
        txtNombre.getDocument().addDocumentListener(new DocumentListener()
        {
            @Override
            public void insertUpdate(DocumentEvent e)
            {
                lblExito.setVisible(false);
            }

            @Override
            public void removeUpdate(DocumentEvent e)
            {
            }

            @Override
            public void changedUpdate(DocumentEvent e)
            {
            }
        });

        // ---- contenedor de tarjetas ----
        pnlCards.setOpaque(false);
        pnlCards.add(pnlPersonales, "personales");
        // si la ventana es chica, el paso 2 se desplaza en vez de aplastar los campos
        JScrollPane spAcademicos = new JScrollPane(envolverAjustable(pnlAcademicos));
        spAcademicos.setBorder(BorderFactory.createEmptyBorder());
        spAcademicos.setOpaque(false);
        spAcademicos.getViewport().setOpaque(false);
        spAcademicos.getVerticalScrollBar().setUnitIncrement(16);
        pnlCards.add(spAcademicos, "academicos");
        raiz.add(pnlCards, BorderLayout.CENTER);

        // ---- carrera ----
        DefaultComboBoxModel<ItemCatalogo> mCarreras = new DefaultComboBoxModel<>();
        mCarreras.addElement(SELECCIONE);
        if (carreras != null)
        {
            for (ItemCatalogo c : carreras)
            {
                mCarreras.addElement(c);
            }
        }
        cmbCarrera.setModel(mCarreras);

        // ---- pie: resumen + botones ----
        JPanel pie = new JPanel(new BorderLayout());
        pie.setBackground(Estilos.CREMA);
        pie.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(2, 0, 0, 0, Estilos.NEGRO),
                BorderFactory.createEmptyBorder(8, 14, 10, 14)));

        lblResumen.setFont(VtnAdministrador.TEXTO);
        lblResumen.setForeground(Estilos.AZUL_OSCURO);
        lblResumen.setBorder(BorderFactory.createEmptyBorder(0, 0, 8, 0));
        pie.add(lblResumen, BorderLayout.NORTH);

        Estilos.estilizarBoton(btnRestablecer);
        VtnAdministrador.compactar(btnRestablecer, 18);
        btnRestablecer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(Estilos.NEGRO, 2), BorderFactory.createEmptyBorder(5, 6, 5, 6)));
        Estilos.icono(btnRestablecer, FontAwesomeSolid.UNDO, 14);
        btnRestablecer.setToolTipText("Volver a los datos originales del alumno");
        btnRestablecer.setVisible(original != null);
        btnRestablecer.addActionListener(e -> llenar(original));

        btnAnterior.setText("Anterior");
        Estilos.estilizarBoton(btnAnterior);
        VtnAdministrador.compactar(btnAnterior, 18);
        Estilos.icono(btnAnterior, FontAwesomeSolid.ARROW_LEFT, 16);
        btnAnterior.setToolTipText("Regresar al paso de datos personales");
        btnAnterior.addActionListener(e -> anterior());

        btnSiguiente.setText("Siguiente");
        Estilos.estilizarBotonPrincipal(btnSiguiente);
        VtnAdministrador.compactar(btnSiguiente, 18);
        Estilos.icono(btnSiguiente, FontAwesomeSolid.ARROW_RIGHT, 16);
        btnSiguiente.setToolTipText("Continuar a datos académicos (Enter)");
        btnSiguiente.addActionListener(e -> siguiente());

        btnGuardar.setText(original == null ? "Guardar alumno" : "Guardar cambios");
        Estilos.estilizarBotonPrincipal(btnGuardar);
        VtnAdministrador.compactar(btnGuardar, 18);
        Estilos.icono(btnGuardar, FontAwesomeSolid.SAVE, 16);
        btnGuardar.setToolTipText("Guardar (Enter)");
        btnGuardar.addActionListener(e -> guardar());

        Estilos.estilizarBoton(btnCancelar);
        VtnAdministrador.compactar(btnCancelar, 18);
        Estilos.icono(btnCancelar, FontAwesomeSolid.TIMES, 16);
        btnCancelar.setText(original == null ? "Cerrar" : "Cancelar");
        btnCancelar.setToolTipText("Salir sin guardar (Esc)");
        btnCancelar.addActionListener(e -> cancelar());

        for (JButton b : new JButton[]
        {
            btnCancelar, btnAnterior, btnSiguiente, btnGuardar
        })
        {
            b.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(Estilos.NEGRO, 2), BorderFactory.createEmptyBorder(5, 10, 5, 10)));
        }

        JPanel der = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        der.setOpaque(false);
        if (original != null)
        {
            der.add(btnRestablecer);
        }
        der.add(btnAnterior);
        der.add(btnCancelar);
        der.add(btnSiguiente);
        der.add(btnGuardar);
        pie.add(der, BorderLayout.SOUTH);
        raiz.add(pie, BorderLayout.SOUTH);

        // Esc cancela mientras el cursor esté dentro del formulario
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelar");
        getActionMap().put("cancelar", VtnAdministrador.accion(this::cancelar));

        actualizarVistaPasos();
    }

    private void seccion(JPanel p, GridBagConstraints g, int fila, String texto)
    {
        JLabel l = new JLabel(texto.toUpperCase());
        Estilos.estilizarBarraSeccion(l);   // barra negra con texto blanco
        g.gridx = 0;
        g.gridy = fila;
        g.gridwidth = 2;
        g.insets = new Insets(fila == 0 ? 0 : 8, 0, 8, 0);
        p.add(l, g);
        g.gridwidth = 1;
    }

    /**
     * Agrega etiqueta + campo + mensaje de error en la fila y columna dadas.
     * "ancho" = cuántas columnas ocupa (1 o 2).
     */
    private void campo(JPanel p, GridBagConstraints g, int fila, int col, int ancho, String texto, JComponent c)
    {
        JLabel titulo = VtnAdministrador.etiqueta(texto);
        titulo.setLabelFor(c);
        JLabel error = new JLabel(" ");
        error.setForeground(ROJO);
        error.setFont(VtnAdministrador.TEXTO.deriveFont(12f));

        JPanel celda = new JPanel(new BorderLayout(0, 3));
        celda.setOpaque(false);
        celda.add(titulo, BorderLayout.NORTH);
        celda.add(c, BorderLayout.CENTER);
        celda.add(error, BorderLayout.SOUTH);
        // mismo ancho base para que las dos columnas queden parejas
        int alto = celda.getPreferredSize().height;
        celda.setPreferredSize(new Dimension(ancho == 2 ? 200 : 100, alto));
        celda.setMinimumSize(new Dimension(ancho == 2 ? 200 : 100, alto));

        g.gridx = col;
        g.gridy = fila;
        g.gridwidth = ancho;
        boolean izq = col == 0 && ancho == 1;
        g.insets = new Insets(0, col == 1 ? 6 : 0, 2, izq ? 6 : 0);
        p.add(celda, g);
        g.gridwidth = 1;

        errores.put(c, error);
        bordes.put(c, c.getBorder());
        titulos.put(c, titulo);
    }

    private JCheckBox agregarCasilla(ItemCatalogo materia)
    {
        JCheckBox chk = new JCheckBox(materia.getNombre());
        chk.putClientProperty("materia", materia);
        chk.setOpaque(false);
        chk.setFont(VtnAdministrador.TEXTO);
        chk.setForeground(Estilos.NEGRO);
        chk.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        chkMaterias.add(chk);
        panelMaterias.add(chk);
        return chk;
    }

    // ==================================================================
    // LLENAR / LEER
    // ==================================================================
    private void llenar(Alumno a)
    {
        String[] partes = descomponerNombre(a.getNombre());
        txtNombre.setText(partes[0]);
        txtApPat.setText(partes[1]);
        txtApMat.setText(partes[2]);
        dcNacimiento.setDate(a.getFechaNaciomiento());
        txtNoControl.setText(a.getNo_control());
        txtNoControl.setEditable(false);
        txtNoControl.setBackground(Estilos.CREMA); // se ve que no se puede cambiar
        txtNoControl.setToolTipText("El No. de control no se puede cambiar");
        txtCorreo.setText(a.getCorreo());
        txtPromedio.setText(String.valueOf(a.getPromedio()));

        ItemCatalogo carrera = a.getCarerra();
        if (((DefaultComboBoxModel<ItemCatalogo>) cmbCarrera.getModel()).getIndexOf(carrera) < 0 && carrera !=null)
        {
            cmbCarrera.addItem(carrera); // carrera que ya no está en el catálogo
        }
        cmbCarrera.setSelectedItem(carrera);

        List<String> suyas = VtnAdministrador.nombresMaterias(a.getMaterias());
        if (a.getMaterias() != null)
        {
            for (ItemCatalogo m : a.getMaterias())
            {
                if (m != null && m.getNombre() != null && buscarCasilla(m.getNombre()) == null)
                {
                    agregarCasilla(m); // materia que ya no está en el catálogo
                }
            }
        }
        for (JCheckBox chk : chkMaterias)
        {
            chk.setSelected(suyas.contains(chk.getText()));
        }
        limpiarErrores();
        actualizarResumen();
    }

    private JCheckBox buscarCasilla(String materia)
    {
        for (JCheckBox chk : chkMaterias)
        {
            if (chk.getText().equals(materia))
            {
                return chk;
            }
        }
        return null;
    }

    private List<ItemCatalogo> materiasMarcadas()
    {
        List<ItemCatalogo> marcadas = new ArrayList<>();
        for (JCheckBox chk : chkMaterias)
        {
            if (chk.isSelected())
            {
                marcadas.add((ItemCatalogo) chk.getClientProperty("materia"));
            }
        }
        return marcadas;
    }

    private String nombreCompleto()
    {
        return (txtNombre.getText().trim() + " " + txtApPat.getText().trim() + " "
                + txtApMat.getText().trim()).trim().replaceAll("\\s+", " ");
    }

    /**
     * Separa "Nombre(s) ApellidoPaterno ApellidoMaterno". Los dos últimos
     * textos son los apellidos; lo demás es el nombre.
     */
    private static String[] descomponerNombre(String completo)
    {
        String[] t = VtnAdministrador.texto(completo).split("\\s+");
        if (t.length >= 3)
        {
            return new String[]
            {
                String.join(" ", java.util.Arrays.copyOf(t, t.length - 2)), t[t.length - 2], t[t.length - 1]
            };
        }
        return new String[]
        {
            t.length > 0 ? t[0] : "", t.length > 1 ? t[1] : "", ""
        };
    }

    // ==================================================================
    // CAMBIOS (solo en edición)
    // ==================================================================
    private void escucharCambios()
    {
        DocumentListener dl = new DocumentListener()
        {
            @Override
            public void insertUpdate(DocumentEvent e)
            {
                actualizarResumen();
            }

            @Override
            public void removeUpdate(DocumentEvent e)
            {
                actualizarResumen();
            }

            @Override
            public void changedUpdate(DocumentEvent e)
            {
                actualizarResumen();
            }
        };
        for (JTextField t : new JTextField[]
        {
            txtNombre, txtApPat, txtApMat, txtNoControl, txtCorreo, txtPromedio
        })
        {
            t.getDocument().addDocumentListener(dl);
            // al escribir en un campo marcado en rojo, se le quita lo rojo
            t.getDocument().addDocumentListener(new DocumentListener()
            {
                @Override
                public void insertUpdate(DocumentEvent e)
                {
                    quitarError(t);
                }

                @Override
                public void removeUpdate(DocumentEvent e)
                {
                    quitarError(t);
                }

                @Override
                public void changedUpdate(DocumentEvent e)
                {
                }
            });
        }
        cmbCarrera.addActionListener(e ->
        {
            quitarError(cmbCarrera);
            actualizarResumen();
        });
        dcNacimiento.addPropertyChangeListener("date", e ->
        {
            quitarError(dcNacimiento);
            actualizarResumen();
        });
        for (JCheckBox chk : chkMaterias)
        {
            chk.addActionListener(e ->
            {
                for (JComponent c : errores.keySet())
                {
                    if (c instanceof JScrollPane)
                    {
                        quitarError(c);
                    }
                }
                actualizarResumen();
            });
        }
    }

    /**
     * Lista de campos que cambiaron respecto al alumno original.
     */
    private List<String> cambios()
    {
        List<String> c = new ArrayList<>();
        if (original == null)
        {
            return c;
        }
        String[] p = descomponerNombre(original.getNombre());
        marcar(txtNombre, !p[0].equals(txtNombre.getText().trim()), c, "Nombre");
        marcar(txtApPat, !p[1].equals(txtApPat.getText().trim()), c, "Apellido paterno");
        marcar(txtApMat, !p[2].equals(txtApMat.getText().trim()), c, "Apellido materno");
        marcar(dcNacimiento, !mismoDia(original.getFechaNaciomiento(), dcNacimiento.getDate()), c, "Fecha");
        marcar(cmbCarrera, !VtnAdministrador.texto(original.getCarerra())
                .equals(VtnAdministrador.texto(cmbCarrera.getSelectedItem())), c, "Carrera");
        marcar(txtCorreo, !VtnAdministrador.texto(original.getCorreo()).equals(txtCorreo.getText().trim()), c, "Correo");
        Double prom = ValidadorAlumno.promedioValido(txtPromedio.getText().trim());
        marcar(txtPromedio, prom == null || prom != original.getPromedio(), c, "Promedio");
        boolean materiasCambiaron = !new java.util.HashSet<>(VtnAdministrador.nombresMaterias(original.getMaterias()))
                .equals(new java.util.HashSet<>(materiasMarcadas()));
        if (materiasCambiaron)
        {
            c.add("Materias");
        }
        return c;
    }

    /**
     * Pinta el título del campo en ámbar con "· modificado" si cambió.
     */
    private void marcar(JComponent campo, boolean cambio, List<String> lista, String nombre)
    {
        JLabel t = titulos.get(campo);
        String base = t.getText().replace("  · MODIFICADO", "");
        t.setText(cambio ? base + "  · MODIFICADO" : base);
        t.setForeground(cambio ? AMBAR : Estilos.AZUL_OSCURO);
        if (cambio)
        {
            lista.add(nombre);
        }
    }

    private static boolean mismoDia(Date a, Date b)
    {
        if (a == null || b == null)
        {
            return Objects.equals(a, b);
        }
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyyMMdd");
        return f.format(a).equals(f.format(b));
    }

    private void actualizarResumen()
    {
        if (original == null)
        {
            lblResumen.setText(pasoActual == 1
                    ? "Paso 1 de 2 · Todos los campos son obligatorios"
                    : "Paso 2 de 2 · Todos los campos son obligatorios");
            return;
        }
        List<String> c = cambios();
        lblResumen.setText(c.isEmpty() ? "Sin cambios"
                : c.size() + (c.size() == 1 ? " cambio: " : " cambios: ") + String.join(", ", c));
        btnGuardar.setEnabled(!c.isEmpty());
        btnRestablecer.setEnabled(!c.isEmpty());
    }

    private void actualizarVistaPasos()
    {
        CardLayout cl = (CardLayout) pnlCards.getLayout();
        if (pasoActual == 1)
        {
            cl.show(pnlCards, "personales");
            btnAnterior.setVisible(false);
            btnSiguiente.setVisible(true);
            btnGuardar.setVisible(false);
            actualizarBotonPorDefecto();
            txtNombre.requestFocusInWindow();
        } else
        {
            cl.show(pnlCards, "academicos");
            btnAnterior.setVisible(true);
            btnSiguiente.setVisible(false);
            btnGuardar.setVisible(true);
            actualizarBotonPorDefecto();
            txtNoControl.requestFocusInWindow();
        }
        indicador.setPaso(pasoActual);
        if (alCambiarPaso != null)
        {
            alCambiarPaso.accept(pasoActual);
        }
        actualizarResumen();
    }

    private void siguiente()
    {
        if (validarDatosPersonales())
        {
            pasoActual = 2;
            actualizarVistaPasos();
        }
    }

    private void anterior()
    {
        limpiarErrores();
        pasoActual = 1;
        actualizarVistaPasos();
    }

    // ==================================================================
    // VALIDAR Y GUARDAR
    // ==================================================================
    private boolean enfocarPrimerError()
    {
        for (Map.Entry<JComponent, JLabel> e : errores.entrySet())
        {
            if (!e.getValue().getText().isBlank())
            {
                JComponent c = e.getKey();
                (c instanceof JDateChooser ? ((JDateChooser) c).getDateEditor().getUiComponent() : c)
                        .requestFocusInWindow();
                return false;
            }
        }
        return true;
    }

    private boolean validarDatosPersonales()
    {
        limpiarErrores();
        String nombre = txtNombre.getText().trim();
        String apPat = txtApPat.getText().trim();
        String apMat = txtApMat.getText().trim();
        Date fecha = dcNacimiento.getDate();

        if (!ValidadorAlumno.nombreValido(nombre))
        {
            marcarError(txtNombre, "Escribe el nombre (solo letras)");
        }
        if (!ValidadorAlumno.nombreValido(apPat))
        {
            marcarError(txtApPat, "Solo letras y espacios");
        }
        if (!ValidadorAlumno.nombreValido(apMat))
        {
            marcarError(txtApMat, "Solo letras y espacios");
        }
        if (ValidadorAlumno.fechaVacia(fecha))
        {
            marcarError(dcNacimiento, "Elige la fecha");
        } else if (ValidadorAlumno.fechaFutura(fecha) || ValidadorAlumno.fechaPasada(fecha))
        {
            marcarError(dcNacimiento, "Entre 1950 y hoy");
        }
        return enfocarPrimerError();
    }

    private boolean validarDatosAcademicos()
    {
        limpiarErrores();
        String correo = txtCorreo.getText().trim();
        String noControl = txtNoControl.getText().trim();

        if (!ValidadorAlumno.validarNumericos(noControl))
        {
            marcarError(txtNoControl, "Solo números");
        } else if (original == null && controller.buscarAlumnoPorNoControl(noControl) != null)
        {
            marcarError(txtNoControl, "Ya está registrado");
        }
        if (ValidadorAlumno.seleccionCb(cmbCarrera.getSelectedIndex()))
        {
            marcarError(cmbCarrera, "Elige una carrera");
        }
        if (!ValidadorAlumno.correoValido(correo))
        {
            marcarError(txtCorreo, "Ej. usuario@dominio.com");
        }
        if (ValidadorAlumno.promedioValido(txtPromedio.getText().trim()) == null)
        {
            marcarError(txtPromedio, "Número entre 0 y 100");
        }
        if (materiasMarcadas().isEmpty())
        {
            marcarError((JComponent) javax.swing.SwingUtilities.getAncestorOfClass(JScrollPane.class, panelMaterias), "Marca al menos una materia");
        }

        return enfocarPrimerError();
    }

    private void marcarError(JComponent c, String msg)
    {
        JLabel l = errores.get(c);
        if (l != null)
        {
            l.setText(msg);
        }
        c.setBorder(c instanceof JTextField
                ? BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(ROJO, 2),
                        BorderFactory.createEmptyBorder(6, 8, 6, 8))
                : BorderFactory.createLineBorder(ROJO, 2));
    }

    /** Mete el panel en un PanelAjustable para que solo se desplace hacia abajo. */
    private static JPanel envolverAjustable(JPanel contenido)
    {
        PanelAjustable p = new PanelAjustable(new BorderLayout());
        p.setOpaque(false);
        p.add(contenido, BorderLayout.CENTER);
        return p;
    }

    /** Quita el mensaje rojo de un solo campo en cuanto el usuario lo corrige. */
    private void quitarError(JComponent c)
    {
        JLabel error = errores.get(c);
        if (error != null && !" ".equals(error.getText()))
        {
            error.setText(" ");
            c.setBorder(bordes.get(c));
        }
    }

    private void limpiarErrores()
    {
        for (Map.Entry<JComponent, JLabel> e : errores.entrySet())
        {
            e.getValue().setText(" ");
            e.getKey().setBorder(bordes.get(e.getKey()));
        }
    }

    private void guardar()
    {
        if (!validarDatosPersonales())
        {
            pasoActual = 1;
            actualizarVistaPasos();
            return;
        }
        if (!validarDatosAcademicos())
        {
            return;
        }
        List<ItemCatalogo> materias = materiasMarcadas();
        Alumno alumno = new Alumno(
                txtNoControl.getText().trim(),
                nombreCompleto(),
                txtCorreo.getText().trim(),
                (ItemCatalogo) cmbCarrera.getSelectedItem(),
                ValidadorAlumno.promedioValido(txtPromedio.getText().trim()),
                dcNacimiento.getDate(),
                materias);

        boolean ok = original == null
                ? controller.agergarAlumno(alumno)
                : controller.actualizarAlumno(alumno);
        if (!ok)
        {
            JOptionPane.showMessageDialog(this,
                    original == null ? "El No. de control ya está registrado." : "No se pudo actualizar el alumno.",
                    "No se guardó", JOptionPane.ERROR_MESSAGE);
            return;
        }
        log.info("Alumno {} {} (No. Control {})", alumno.getNombre(),
                original == null ? "registrado" : "actualizado", alumno.getNo_control());
        if (original == null)
        {
            limpiarFormulario();
            // aviso dentro del formulario: no interrumpe si se registran varios seguidos
            lblExito.setText("<html><b>" + alumno.getNombre() + "</b> quedó registrado. "
                    + "Puedes capturar otro alumno o pulsar Cerrar.</html>");
            lblExito.setVisible(true);
            if (alTerminar != null)
            {
                alTerminar.accept(alumno);
            }
        } else
        {
            alTerminar.accept(alumno);
        }
    }

    public void limpiarFormulario()
    {
        txtNombre.setText("");
        txtApPat.setText("");
        txtApMat.setText("");
        dcNacimiento.setDate(null);
        txtNoControl.setText("");
        cmbCarrera.setSelectedIndex(0);
        txtCorreo.setText("");
        txtPromedio.setText("");
        for (JCheckBox chk : chkMaterias)
        {
            chk.setSelected(false);
        }
        limpiarErrores();
        pasoActual = 1;
        actualizarVistaPasos();
    }

    /**
     * Sale sin guardar; si hay datos escritos pregunta antes de perderlos.
     */
    private void cancelar()
    {
        boolean hayDatos = original == null
                ? !nombreCompleto().isEmpty() || !txtNoControl.getText().isBlank() || !txtCorreo.getText().isBlank()
                : !cambios().isEmpty();
        if (hayDatos)
        {
            Object[] opciones =
            {
                "Descartar", "Seguir editando"
            };
            int r = JOptionPane.showOptionDialog(this, "Hay datos sin guardar. ¿Descartarlos?",
                    "Salir sin guardar", JOptionPane.YES_NO_OPTION, JOptionPane.QUESTION_MESSAGE,
                    null, opciones, opciones[1]);
            if (r != 0)
            {
                return;
            }
        }
        alTerminar.accept(null);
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
            return false;
        }
    }

    /**
     * Indicador de pasos: ① Datos personales ——— ② Datos académicos. El paso
     * actual va en turquesa y el terminado lleva una palomita.
     */
    private static class IndicadorPasos extends JComponent
    {

        private int paso = 1;

        IndicadorPasos()
        {
            setPreferredSize(new Dimension(400, 34));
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
            java.awt.Font f = Estilos.fuente(java.awt.Font.PLAIN, 20);
            g.setFont(f);
            java.awt.FontMetrics fm = g.getFontMetrics();
            int d = 30, y = (getHeight() - d) / 2;
            String t1 = "DATOS PERSONALES", t2 = "DATOS ACADÉMICOS";
            int x1 = 0;
            int xt1 = x1 + d + 10;
            int x2 = getWidth() - d - 10 - fm.stringWidth(t2);
            int xt2 = x2 + d + 10;
            // línea entre los pasos
            g.setColor(paso == 2 ? Estilos.AZUL_OSCURO : new java.awt.Color(0xBFD3D3));
            g.fillRect(xt1 + fm.stringWidth(t1) + 14, getHeight() / 2 - 1,
                    Math.max(0, x2 - 14 - (xt1 + fm.stringWidth(t1) + 14)), 2);
            circulo(g, x1, y, d, "1", paso == 1, paso == 2);
            circulo(g, x2, y, d, "2", paso == 2, false);
            int ty = getHeight() / 2 + fm.getAscent() / 2 - 2;
            g.setColor(paso == 1 ? Estilos.NEGRO : Estilos.GRIS_TEXTO);
            g.drawString(t1, xt1, ty);
            g.setColor(paso == 2 ? Estilos.NEGRO : Estilos.GRIS_TEXTO);
            g.drawString(t2, xt2, ty);
            g.dispose();
        }

        private void circulo(java.awt.Graphics2D g, int x, int y, int d, String n, boolean actual, boolean hecho)
        {
            g.setColor(actual ? Estilos.NARANJA : (hecho ? Estilos.AZUL_OSCURO : java.awt.Color.WHITE));
            g.fillOval(x, y, d, d);
            g.setColor(Estilos.NEGRO);
            g.setStroke(new java.awt.BasicStroke(2f));
            g.drawOval(x + 1, y + 1, d - 2, d - 2);
            if (hecho)
            {
                g.setColor(java.awt.Color.WHITE);
                g.setStroke(new java.awt.BasicStroke(3f, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                g.drawPolyline(new int[]
                {
                    x + 8, x + 13, x + 22
                }, new int[]
                {
                    y + 15, y + 20, y + 10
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
