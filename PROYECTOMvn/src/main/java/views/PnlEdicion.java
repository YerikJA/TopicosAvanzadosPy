package views;

import controller.AlumnoController;
import estilos.Estilos;
import exception.AppException;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.DefaultComboBoxModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.border.Border;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import model.Alumno;
import model.Domicilio;
import model.ItemCatalogo;
import model.Sexo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import validaciones.ValidadorAlumno;

/**
 * EDICIÓN de un alumno DENTRO de la ventana principal (no es ventana
 * emergente). Ocupa el lugar de la tabla y, mientras tanto, la ficha de la
 * derecha sigue mostrando cómo está guardado el alumno, para comparar.
 *
 * El diseño está en PnlEdicion.form (ábrelo con el diseñador de NetBeans). Los
 * campos se crean ahí; después prepararCampos() les pone estilo, las
 * opciones de los combos y las casillas de materias.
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
public class PnlEdicion extends javax.swing.JPanel
{

    private static final Logger log = LoggerFactory.getLogger(PnlEdicion.class);

    private static final ItemCatalogo ELIGE_CARRERA = new ItemCatalogo(0, "Elige una carrera");
    private static final Sexo ELIGE_SEXO = new Sexo("", "Elige una opción");
    private static final java.awt.Color AMBAR = new java.awt.Color(0xC27C0E); // campos que cambiaron

    private final AlumnoController controller;
    private final Alumno original;
    // casillas de materias (salen del catálogo, por eso se crean en código)
    private final List<JCheckBox> chkMaterias = new ArrayList<>();
    // mensaje de error y borde original de cada campo
    private final Map<JComponent, JLabel> errores = new LinkedHashMap<>();
    private final Map<JComponent, Border> bordes = new LinkedHashMap<>();
    private final Map<JComponent, JLabel> titulos = new LinkedHashMap<>(); // para marcar en ámbar lo que cambió
    private final Consumer<Alumno> alTerminar;
    private boolean guardando = false;

    /** Al moverse con Tab, la pantalla se desplaza para que el campo se vea. */
    private final PropertyChangeListener seguirFoco = e ->
    {
        if (e.getNewValue() instanceof JComponent c && SwingUtilities.isDescendingFrom(c, this.cuerpo)) // "this.": cuerpo se declara abajo (initComponents)
        {
            mostrarEnPantalla(c);
        }
    };

    public PnlEdicion(AlumnoController controller, List<ItemCatalogo> carreras,
            List<ItemCatalogo> materias, List<Sexo> sexos, Alumno original, Consumer<Alumno> alTerminar)
    {
        this.controller = controller;
        this.original = original;
        this.alTerminar = alTerminar;
        initComponents();
        prepararCampos(carreras, materias, sexos);

        lblTitulo.setText("EDITANDO A " + original.getNombre());
        lblSub.setText("No. de control " + original.getNo_control() + "  ·  este número no se puede cambiar");

        // cada celda del .form: título, campo y mensaje de error
        registrar(pnlCeldaNombre, lblTitNombre, txtNombre, lblErrNombre);
        registrar(pnlCeldaNacimiento, lblTitNacimiento, dcNacimiento, lblErrNacimiento);
        registrar(pnlCeldaApPat, lblTitApPat, txtApPat, lblErrApPat);
        registrar(pnlCeldaApMat, lblTitApMat, txtApMat, lblErrApMat);
        registrar(pnlCeldaSexo, lblTitSexo, cmbSexo, lblErrSexo);
        registrar(pnlCeldaCorreo, lblTitCorreo, txtCorreo, lblErrCorreo);
        registrar(pnlCeldaCalle, lblTitCalle, txtCalle, lblErrCalle);
        registrar(pnlCeldaCp, lblTitCp, txtCp, lblErrCp);
        registrar(pnlCeldaCarrera, lblTitCarrera, cmbCarrera, lblErrCarrera);
        registrar(pnlCeldaSemestre, lblTitSemestre, cmbSemestre, lblErrSemestre);
        registrar(pnlCeldaPromedio, lblTitPromedio, txtPromedio, lblErrPromedio);
        registrar(pnlCeldaMaterias, lblTitMaterias, spMaterias, lblErrMaterias);

        // Esc cancela mientras el cursor esté dentro del panel
        getInputMap(WHEN_ANCESTOR_OF_FOCUSED_COMPONENT)
                .put(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), "cancelar");
        getActionMap().put("cancelar", VtnAdministrador.accion(this::pedirCerrar));

        llenar(original);
        alCambiar(this::actualizarResumen);
        actualizarResumen();
    }

    public void enfocar()
    {
        SwingUtilities.invokeLater(txtNombre::requestFocusInWindow);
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
    // CAMPOS: estilo, leer, errores en rojo
    // ==================================================================
    /**
     * Lo que el .form no puede hacer: opciones de sexo y carrera (llegan del
     * catálogo), casillas de materias y el interior del calendario. Va después
     * de initComponents() (el estilo de cada campo ya está en el .form).
     */
    private void prepararCampos(List<ItemCatalogo> carreras, List<ItemCatalogo> materias, List<Sexo> sexos)
    {
        // ---- fecha: lo de adentro del calendario (el .form no llega ahí) ----
        for (Component c : dcNacimiento.getComponents())
        {
            if (c instanceof JTextField)
            {
                c.setFont(VtnAdministrador.TEXTO); // la fuente de títulos cortaba la fecha
                ((JTextField) c).setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 8));
            } else if (c instanceof JButton)
            {
                // botón del calendario dentro del borde, separado por una línea
                JButton b = (JButton) c;
                b.setBorder(BorderFactory.createMatteBorder(0, 2, 0, 0, Estilos.NEGRO));
                b.setPreferredSize(new Dimension(40, 36)); // 4 menos que el campo
                b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                b.setToolTipText("Abrir calendario");
            }
        }

        // ---- sexo y carrera: las opciones llegan del catálogo ----
        DefaultComboBoxModel<Sexo> mSexo = new DefaultComboBoxModel<>();
        mSexo.addElement(ELIGE_SEXO);
        if (sexos != null)
        {
            for (Sexo s : sexos)
            {
                mSexo.addElement(s);
            }
        }
        cmbSexo.setModel(mSexo);

        DefaultComboBoxModel<ItemCatalogo> mCarreras = new DefaultComboBoxModel<>();
        mCarreras.addElement(ELIGE_CARRERA);
        if (carreras != null)
        {
            for (ItemCatalogo c : carreras)
            {
                mCarreras.addElement(c);
            }
        }
        cmbCarrera.setModel(mCarreras);

        // ---- materias: una casilla por materia del catálogo, en 2 columnas ----
        if (materias != null)
        {
            for (ItemCatalogo m : materias)
            {
                JCheckBox chk = new JCheckBox(m.getNombre());
                chk.putClientProperty("materia", m);
                chk.setOpaque(false);
                chk.setFont(VtnAdministrador.TEXTO);
                chk.setForeground(Estilos.NEGRO);
                chk.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                chkMaterias.add(chk);
                panelMaterias.add(chk);
            }
        }
        if (chkMaterias.isEmpty())
        {
            JLabel sin = new JLabel("  No hay materias activas en el catálogo.");
            sin.setFont(VtnAdministrador.TEXTO);
            sin.setForeground(Estilos.GRIS_TEXTO);
            pnlMateriasFondo.add(sin, BorderLayout.CENTER);
        }
    }

    /**
     * Conecta una celda del .form: título arriba, campo en medio y, abajo, la
     * etiqueta del mensaje rojo.
     */
    private void registrar(JPanel celda, JLabel titulo, JComponent c, JLabel error)
    {
        // ancho base pequeño: así dos celdas en la misma fila miden lo mismo
        int alto = celda.getPreferredSize().height;
        celda.setPreferredSize(new Dimension(100, alto));
        celda.setMinimumSize(new Dimension(100, alto));
        errores.put(c, error);
        bordes.put(c, c.getBorder());
        titulos.put(c, titulo);
    }

    private JTextField[] textos()
    {
        return new JTextField[]
        {
            txtNombre, txtApPat, txtApMat, txtCorreo, txtCalle, txtCp, txtPromedio
        };
    }


    /**
     * Arma el alumno con lo capturado (nombres y calle en MAYÚSCULAS, correo
     * en minúsculas, como los guarda la base). Se llama después de los if del botón.
     */
    private Alumno leer(String noControl)
    {
        String apMat = VtnAdministrador.limpio(txtApMat.getText()).toUpperCase();
        return new Alumno(
                noControl,
                VtnAdministrador.limpio(txtNombre.getText()).toUpperCase(),
                VtnAdministrador.limpio(txtApPat.getText()).toUpperCase(),
                apMat.isEmpty() ? null : apMat,
                txtCorreo.getText().trim().toLowerCase(),
                (Sexo) cmbSexo.getSelectedItem(),
                (ItemCatalogo) cmbCarrera.getSelectedItem(),
                cmbSemestre.getSelectedIndex(),
                ValidadorAlumno.promedioValido(txtPromedio.getText()),
                dcNacimiento.getDate(),
                materiasMarcadas(),
                new Domicilio(VtnAdministrador.limpio(txtCalle.getText()).toUpperCase(), txtCp.getText().trim()));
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


    /** Bloquea o desbloquea todos los campos (mientras se guarda). */
    private void setHabilitado(boolean si)
    {
        for (JComponent c : new JComponent[]
        {
            txtNombre, txtApPat, txtApMat, dcNacimiento, cmbSexo, txtCorreo,
            txtCalle, txtCp, cmbCarrera, cmbSemestre, txtPromedio
        })
        {
            c.setEnabled(si);
        }
        for (JCheckBox chk : chkMaterias)
        {
            chk.setEnabled(si);
        }
    }


    /** Ejecuta "r" cada vez que el usuario cambia cualquier campo. */
    private void alCambiar(Runnable r)
    {
        for (JTextField t : textos())
        {
            t.getDocument().addDocumentListener(new DocumentListener()
            {
                @Override
                public void insertUpdate(DocumentEvent e)
                {
                    quitarError(t);
                    r.run();
                }

                @Override
                public void removeUpdate(DocumentEvent e)
                {
                    quitarError(t);
                    r.run();
                }

                @Override
                public void changedUpdate(DocumentEvent e)
                {
                }
            });
        }
        for (JComboBox<?> c : new JComboBox<?>[]
        {
            cmbSexo, cmbCarrera, cmbSemestre
        })
        {
            c.addActionListener(e ->
            {
                quitarError(c);
                r.run();
            });
        }
        dcNacimiento.addPropertyChangeListener("date", e ->
        {
            quitarError(dcNacimiento);
            r.run();
        });
        for (JCheckBox chk : chkMaterias)
        {
            chk.addActionListener(e ->
            {
                quitarError(spMaterias);
                r.run();
            });
        }
    }


    /**
     * Marca un campo en rojo con su mensaje y le pone el cursor (también sirve
     * para errores de la BD).
     */
    private void marcarError(JComponent c, String msg)
    {
        JLabel l = errores.get(c);
        if (l != null)
        {
            l.setText(msg);
            Estilos.icono(l, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.EXCLAMATION_CIRCLE, 12);
            // baja la pantalla hasta la celda (título, campo y mensaje) para que se vea
            if (l.getParent() instanceof JComponent celda)
            {
                celda.scrollRectToVisible(new java.awt.Rectangle(celda.getSize()));
            }
        }
        c.setBorder(c instanceof JTextField
                ? BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(VtnAdministrador.ROJO, 2),
                        BorderFactory.createEmptyBorder(6, 8, 6, 8))
                : BorderFactory.createLineBorder(VtnAdministrador.ROJO, 2));
        if (c == dcNacimiento)
        {
            dcNacimiento.getDateEditor().getUiComponent().requestFocusInWindow();
        } else if (c == spMaterias && !chkMaterias.isEmpty())
        {
            chkMaterias.get(0).requestFocusInWindow();
        } else
        {
            c.requestFocusInWindow();
        }
    }


    /** Quita el mensaje rojo de un solo campo en cuanto el usuario lo corrige. */
    private void quitarError(JComponent c)
    {
        JLabel error = errores.get(c);
        if (error != null && !" ".equals(error.getText()))
        {
            error.setText(" ");
            error.setIcon(null);
            c.setBorder(bordes.get(c));
        }
    }


    private void limpiarErrores()
    {
        for (JComponent c : errores.keySet())
        {
            quitarError(c);
        }
    }


    // ==================================================================
    // LLENAR / LEER
    // ==================================================================
    private void llenar(Alumno a)
    {
        txtNombre.setText(VtnAdministrador.texto(a.getNombres()));
        txtApPat.setText(VtnAdministrador.texto(a.getApellidoPat()));
        txtApMat.setText(VtnAdministrador.texto(a.getApellidoMat()));
        dcNacimiento.setDate(a.getFechaNaciomiento());
        seleccionar(cmbSexo, a.getSexo());
        txtCorreo.setText(VtnAdministrador.texto(a.getCorreo()));
        Domicilio d = a.getDomicilio();
        txtCalle.setText(d == null ? "" : VtnAdministrador.texto(d.getCalle()));
        txtCp.setText(d == null ? "" : VtnAdministrador.texto(d.getCodigoPostal()));
        seleccionar(cmbCarrera, a.getCarerra());
        cmbSemestre.setSelectedIndex(ValidadorAlumno.semestreValido(a.getSemestre()) ? a.getSemestre() : 0);
        txtPromedio.setText(VtnAdministrador.formatoPromedio(a.getPromedio()));

        List<String> suyas = VtnAdministrador.nombresMaterias(a.getMaterias());
        for (JCheckBox chk : chkMaterias)
        {
            chk.setSelected(suyas.contains(chk.getText()));
        }
        limpiarErrores();
    }


    /** Selecciona el elemento; si ya no está en el catálogo, lo agrega. */
    private static <T> void seleccionar(JComboBox<T> combo, T valor)
    {
        if (valor == null)
        {
            combo.setSelectedIndex(0);
            return;
        }
        if (((DefaultComboBoxModel<T>) combo.getModel()).getIndexOf(valor) < 0)
        {
            combo.addItem(valor);
        }
        combo.setSelectedItem(valor);
    }


    /**
     * Lista de campos que cambiaron respecto al alumno original. Además pinta
     * el título de esos campos en ámbar con "· MODIFICADO".
     */
    private List<String> cambios(Alumno o)
    {
        List<String> c = new ArrayList<>();
        Domicilio d = o.getDomicilio();
        marcar(txtNombre, !igual(o.getNombres(), txtNombre.getText()), c, "Nombre", o.getNombres());
        marcar(txtApPat, !igual(o.getApellidoPat(), txtApPat.getText()), c, "Apellido paterno", o.getApellidoPat());
        marcar(txtApMat, !igual(o.getApellidoMat(), txtApMat.getText()), c, "Apellido materno", o.getApellidoMat());
        marcar(dcNacimiento, !mismoDia(o.getFechaNaciomiento(), dcNacimiento.getDate()), c, "Fecha",
                o.getFechaNaciomiento() == null ? null
                : new java.text.SimpleDateFormat("dd/MM/yyyy").format(o.getFechaNaciomiento()));
        Object sexoElegido = cmbSexo.getSelectedIndex() > 0 ? cmbSexo.getSelectedItem() : null;
        marcar(cmbSexo, !Objects.equals(o.getSexo(), sexoElegido), c, "Sexo", VtnAdministrador.texto(o.getSexo()));
        marcar(txtCorreo, !VtnAdministrador.texto(o.getCorreo()).equalsIgnoreCase(txtCorreo.getText().trim()), c,
                "Correo", o.getCorreo());
        marcar(txtCalle, !igual(d == null ? "" : d.getCalle(), txtCalle.getText()), c, "Calle",
                d == null ? null : d.getCalle());
        marcar(txtCp, !VtnAdministrador.texto(d == null ? "" : d.getCodigoPostal()).equals(txtCp.getText().trim()), c,
                "C.P.", d == null ? null : d.getCodigoPostal());
        marcar(cmbCarrera, !Objects.equals(o.getCarerra(), cmbCarrera.getSelectedItem()), c, "Carrera",
                VtnAdministrador.texto(o.getCarerra()));
        marcar(cmbSemestre, o.getSemestre() != cmbSemestre.getSelectedIndex(), c, "Semestre",
                o.getSemestre() > 0 ? o.getSemestre() + "°" : null);
        Double prom = ValidadorAlumno.promedioValido(txtPromedio.getText());
        marcar(txtPromedio, prom == null || Math.abs(prom - o.getPromedio()) > 0.001, c, "Promedio",
                VtnAdministrador.formatoPromedio(o.getPromedio()));
        boolean materiasCambiaron = !new HashSet<>(VtnAdministrador.nombresMaterias(o.getMaterias()))
                .equals(new HashSet<>(VtnAdministrador.nombresMaterias(materiasMarcadas())));
        marcar(spMaterias, materiasCambiaron, c, "Materias", null); // la lista anterior se ve en la ficha
        return c;
    }


    /**
     * Pinta el título del campo en ámbar si cambió, con lo que tenía antes:
     * "PROMEDIO (0 A 10)  · CAMBIÓ (ANTES: 8.5)". Así no hay que recordar el
     * dato original.
     */
    private void marcar(JComponent campo, boolean cambio, List<String> lista, String nombre, String antes)
    {
        JLabel t = titulos.get(campo);
        if (t != null)
        {
            String base = (String) t.getClientProperty("textoBase");
            if (base == null)
            {
                base = t.getText();
                t.putClientProperty("textoBase", base);
            }
            String previo = antes == null || antes.isBlank() ? "vacío" : antes.trim();
            if (previo.length() > 28)
            {
                previo = previo.substring(0, 26) + "…";
            }
            t.setText(!cambio ? base
                    : campo == spMaterias ? base + "  · CAMBIÓ"
                    : base + "  · CAMBIÓ (ANTES: " + previo.toUpperCase() + ")");
            t.setForeground(cambio ? AMBAR : Estilos.AZUL_OSCURO);
            t.setToolTipText(cambio && campo != spMaterias ? "Antes decía: " + previo : null);
        }
        if (cambio)
        {
            lista.add(nombre);
        }
    }


    /** Compara sin importar mayúsculas ni espacios de sobra. */
    private static boolean igual(String guardado, String escrito)
    {
        return VtnAdministrador.limpio(guardado).equalsIgnoreCase(VtnAdministrador.limpio(escrito));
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

    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents()
    {
        java.awt.GridBagConstraints gridBagConstraints;

        pnlEncabezado = new javax.swing.JPanel();
        pnlTextos = new javax.swing.JPanel();
        lblTitulo = new javax.swing.JLabel();
        lblSub = new javax.swing.JLabel();
        pnlSaltos = new javax.swing.JPanel();
        lblIr = new javax.swing.JLabel();
        btnIrPersonales = new javax.swing.JButton();
        btnIrDomicilio = new javax.swing.JButton();
        btnIrAcademicos = new javax.swing.JButton();
        scroll = new javax.swing.JScrollPane();
        pnlAjustable = new views.VtnAdministrador.PanelAjustable();
        cuerpo = new javax.swing.JPanel();
        lblAyuda = new javax.swing.JLabel();
        lblSeccionPersonales = new javax.swing.JLabel();
        estilos.Estilos.estilizarBarraSeccion(lblSeccionPersonales); // barra negra con texto blanco
        pnlCeldaNombre = new javax.swing.JPanel();
        lblTitNombre = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitNombre);
        txtNombre = views.VtnAdministrador.campoTexto("Ej. Luis Alberto", 16);
        estilos.Estilos.estilizarCampo(txtNombre);
        lblErrNombre = new javax.swing.JLabel();
        pnlCeldaNacimiento = new javax.swing.JPanel();
        lblTitNacimiento = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitNacimiento);
        dcNacimiento = new com.toedter.calendar.JDateChooser();
        estilos.Estilos.estilizarFecha(dcNacimiento);
        lblErrNacimiento = new javax.swing.JLabel();
        pnlCeldaApPat = new javax.swing.JPanel();
        lblTitApPat = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitApPat);
        txtApPat = views.VtnAdministrador.campoTexto("Ej. Estrada", 16);
        estilos.Estilos.estilizarCampo(txtApPat);
        lblErrApPat = new javax.swing.JLabel();
        pnlCeldaApMat = new javax.swing.JPanel();
        lblTitApMat = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitApMat);
        txtApMat = views.VtnAdministrador.campoTexto("Ej. Peña  (si no tiene, déjalo vacío)", 16);
        estilos.Estilos.estilizarCampo(txtApMat);
        lblErrApMat = new javax.swing.JLabel();
        pnlCeldaSexo = new javax.swing.JPanel();
        lblTitSexo = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitSexo);
        cmbSexo = new javax.swing.JComboBox<>();
        views.VtnAdministrador.estilizarCombo(cmbSexo);
        lblErrSexo = new javax.swing.JLabel();
        pnlCeldaCorreo = new javax.swing.JPanel();
        lblTitCorreo = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitCorreo);
        txtCorreo = views.VtnAdministrador.campoTexto("Ej. luis.estrada@gmail.com", 16);
        estilos.Estilos.estilizarCampo(txtCorreo);
        lblErrCorreo = new javax.swing.JLabel();
        lblSeccionDomicilio = new javax.swing.JLabel();
        estilos.Estilos.estilizarBarraSeccion(lblSeccionDomicilio); // barra negra con texto blanco
        pnlCeldaCalle = new javax.swing.JPanel();
        lblTitCalle = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitCalle);
        txtCalle = views.VtnAdministrador.campoTexto("Ej. Av. Reforma 123", 16);
        estilos.Estilos.estilizarCampo(txtCalle);
        lblErrCalle = new javax.swing.JLabel();
        pnlCeldaCp = new javax.swing.JPanel();
        lblTitCp = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitCp);
        txtCp = views.VtnAdministrador.campoTexto("5 números, ej. 50050", 6);
        estilos.Estilos.estilizarCampo(txtCp);
        views.VtnAdministrador.soloPermitir(txtCp, "[0-9]", 5); // el C.P. no acepta letras ni más de 5
        lblErrCp = new javax.swing.JLabel();
        lblSeccionAcademicos = new javax.swing.JLabel();
        estilos.Estilos.estilizarBarraSeccion(lblSeccionAcademicos); // barra negra con texto blanco
        pnlCeldaCarrera = new javax.swing.JPanel();
        lblTitCarrera = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitCarrera);
        cmbCarrera = new javax.swing.JComboBox<>();
        views.VtnAdministrador.estilizarCombo(cmbCarrera);
        lblErrCarrera = new javax.swing.JLabel();
        pnlCeldaSemestre = new javax.swing.JPanel();
        lblTitSemestre = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitSemestre);
        cmbSemestre = new javax.swing.JComboBox<>();
        views.VtnAdministrador.estilizarCombo(cmbSemestre);
        lblErrSemestre = new javax.swing.JLabel();
        pnlCeldaPromedio = new javax.swing.JPanel();
        lblTitPromedio = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitPromedio);
        txtPromedio = views.VtnAdministrador.campoTexto("Ej. 8.5", 6);
        estilos.Estilos.estilizarCampo(txtPromedio);
        views.VtnAdministrador.soloPermitir(txtPromedio, "[0-9.,]", 5); // solo números y punto
        lblErrPromedio = new javax.swing.JLabel();
        pnlCeldaMaterias = new javax.swing.JPanel();
        lblTitMaterias = new javax.swing.JLabel();
        estilos.Estilos.estilizarEtiqueta(lblTitMaterias);
        spMaterias = new javax.swing.JScrollPane();
        estilos.Estilos.estilizarScroll(spMaterias);
        pnlMateriasFondo = new javax.swing.JPanel();
        panelMaterias = new javax.swing.JPanel();
        lblErrMaterias = new javax.swing.JLabel();
        rellenoCuerpo = new javax.swing.Box.Filler(new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 0), new java.awt.Dimension(0, 32767));
        pnlPie = new javax.swing.JPanel();
        lblResumen = new javax.swing.JLabel();
        pnlBotones = new javax.swing.JPanel();
        btnRestablecer = new javax.swing.JButton();
        estilos.Estilos.estilizarBoton(btnRestablecer);
        btnCancelar = new javax.swing.JButton();
        estilos.Estilos.estilizarBoton(btnCancelar);
        btnGuardar = new javax.swing.JButton();
        estilos.Estilos.estilizarBotonPrincipal(btnGuardar);

        setBackground(estilos.Estilos.CREMA_CLARO);
        setLayout(new java.awt.BorderLayout());

        pnlEncabezado.setOpaque(false);
        pnlEncabezado.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(0, 0, 2, 0, estilos.Estilos.NEGRO), javax.swing.BorderFactory.createEmptyBorder(12, 22, 10, 22)));
        pnlEncabezado.setLayout(new java.awt.BorderLayout(0, 10));

        pnlTextos.setOpaque(false);
        pnlTextos.setLayout(new java.awt.BorderLayout(0, 2));

        lblTitulo.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 28));
        lblTitulo.setForeground(estilos.Estilos.AZUL);
        lblTitulo.setText("EDITANDO A ...");
        pnlTextos.add(lblTitulo, java.awt.BorderLayout.NORTH);

        lblSub.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblSub.setForeground(estilos.Estilos.GRIS_TEXTO.darker());
        lblSub.setIconTextGap(8);
        lblSub.setText("No. de control ...  ·  este número no se puede cambiar");
        estilos.Estilos.icono(lblSub, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.LOCK, 13);
        pnlTextos.add(lblSub, java.awt.BorderLayout.CENTER);

        pnlEncabezado.add(pnlTextos, java.awt.BorderLayout.NORTH);

        pnlSaltos.setOpaque(false);
        pnlSaltos.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 8, 0));

        lblIr.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblIr.setForeground(estilos.Estilos.GRIS_TEXTO.darker());
        lblIr.setText("Ir a:");
        pnlSaltos.add(lblIr);

        btnIrPersonales.setFont(views.VtnAdministrador.TEXTO.deriveFont(java.awt.Font.BOLD, 14f));
        btnIrPersonales.setForeground(estilos.Estilos.AZUL);
        btnIrPersonales.setText("Datos personales");
        btnIrPersonales.setToolTipText("Ir a la sección Datos personales");
        btnIrPersonales.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.AZUL_SUAVE, 1), javax.swing.BorderFactory.createEmptyBorder(3, 10, 3, 10)));
        btnIrPersonales.setContentAreaFilled(false);
        btnIrPersonales.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        btnIrPersonales.setFocusPainted(false);
        estilos.Estilos.icono(btnIrPersonales, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.ID_CARD, 13);
        btnIrPersonales.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnIrPersonalesActionPerformed(evt);
            }
        });
        pnlSaltos.add(btnIrPersonales);

        btnIrDomicilio.setFont(views.VtnAdministrador.TEXTO.deriveFont(java.awt.Font.BOLD, 14f));
        btnIrDomicilio.setForeground(estilos.Estilos.AZUL);
        btnIrDomicilio.setText("Domicilio");
        btnIrDomicilio.setToolTipText("Ir a la sección Domicilio");
        btnIrDomicilio.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.AZUL_SUAVE, 1), javax.swing.BorderFactory.createEmptyBorder(3, 10, 3, 10)));
        btnIrDomicilio.setContentAreaFilled(false);
        btnIrDomicilio.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        btnIrDomicilio.setFocusPainted(false);
        estilos.Estilos.icono(btnIrDomicilio, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.HOME, 13);
        btnIrDomicilio.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnIrDomicilioActionPerformed(evt);
            }
        });
        pnlSaltos.add(btnIrDomicilio);

        btnIrAcademicos.setFont(views.VtnAdministrador.TEXTO.deriveFont(java.awt.Font.BOLD, 14f));
        btnIrAcademicos.setForeground(estilos.Estilos.AZUL);
        btnIrAcademicos.setText("Datos académicos");
        btnIrAcademicos.setToolTipText("Ir a la sección Datos académicos");
        btnIrAcademicos.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.AZUL_SUAVE, 1), javax.swing.BorderFactory.createEmptyBorder(3, 10, 3, 10)));
        btnIrAcademicos.setContentAreaFilled(false);
        btnIrAcademicos.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
        btnIrAcademicos.setFocusPainted(false);
        estilos.Estilos.icono(btnIrAcademicos, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.GRADUATION_CAP, 13);
        btnIrAcademicos.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnIrAcademicosActionPerformed(evt);
            }
        });
        pnlSaltos.add(btnIrAcademicos);

        pnlEncabezado.add(pnlSaltos, java.awt.BorderLayout.SOUTH);

        add(pnlEncabezado, java.awt.BorderLayout.NORTH);

        scroll.setBorder(javax.swing.BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);

        pnlAjustable.setOpaque(false);
        pnlAjustable.setLayout(new java.awt.BorderLayout());

        cuerpo.setOpaque(false);
        cuerpo.setBorder(javax.swing.BorderFactory.createEmptyBorder(12, 22, 12, 22));
        cuerpo.setLayout(new java.awt.GridBagLayout());

        lblAyuda.setFont(views.VtnAdministrador.TEXTO.deriveFont(14f));
        lblAyuda.setForeground(estilos.Estilos.AZUL_OSCURO);
        lblAyuda.setIconTextGap(8);
        lblAyuda.setText("<html>Cambia solo lo que necesites. Lo que modifiques se marca en <font color='#C27C0E'><b>ámbar</b></font> con lo que tenía antes, y a la derecha ves cómo está guardado ahora.</html>");
        estilos.Estilos.icono(lblAyuda, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.INFO_CIRCLE, 15);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 0;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 12, 0);
        cuerpo.add(lblAyuda, gridBagConstraints);

        lblSeccionPersonales.setForeground(java.awt.Color.WHITE);
        lblSeccionPersonales.setIconTextGap(10);
        lblSeccionPersonales.setText("DATOS PERSONALES");
        estilos.Estilos.icono(lblSeccionPersonales, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.ID_CARD, 17);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 1;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 10, 0);
        cuerpo.add(lblSeccionPersonales, gridBagConstraints);

        pnlCeldaNombre.setOpaque(false);
        pnlCeldaNombre.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitNombre.setText("NOMBRE(S)");
        lblTitNombre.setLabelFor(txtNombre);
        pnlCeldaNombre.add(lblTitNombre, java.awt.BorderLayout.NORTH);
        txtNombre.setFont(views.VtnAdministrador.TEXTO);
        txtNombre.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtNombre.setMinimumSize(new java.awt.Dimension(120, 40));
        txtNombre.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaNombre.add(txtNombre, java.awt.BorderLayout.CENTER);

        lblErrNombre.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrNombre.setForeground(views.VtnAdministrador.ROJO);
        lblErrNombre.setText(" ");
        pnlCeldaNombre.add(lblErrNombre, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 8);
        cuerpo.add(pnlCeldaNombre, gridBagConstraints);

        pnlCeldaNacimiento.setOpaque(false);
        pnlCeldaNacimiento.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitNacimiento.setText("FECHA DE NACIMIENTO");
        lblTitNacimiento.setLabelFor(dcNacimiento);
        pnlCeldaNacimiento.add(lblTitNacimiento, java.awt.BorderLayout.NORTH);
        dcNacimiento.setDateFormatString("dd/MM/yyyy");
        dcNacimiento.setToolTipText("Escribe la fecha (dd/mm/aaaa) o elígela con el calendario");
        dcNacimiento.setMinimumSize(new java.awt.Dimension(120, 40));
        dcNacimiento.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaNacimiento.add(dcNacimiento, java.awt.BorderLayout.CENTER);

        lblErrNacimiento.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrNacimiento.setForeground(views.VtnAdministrador.ROJO);
        lblErrNacimiento.setText(" ");
        pnlCeldaNacimiento.add(lblErrNacimiento, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 8, 4, 0);
        cuerpo.add(pnlCeldaNacimiento, gridBagConstraints);

        pnlCeldaApPat.setOpaque(false);
        pnlCeldaApPat.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitApPat.setText("APELLIDO PATERNO");
        lblTitApPat.setLabelFor(txtApPat);
        pnlCeldaApPat.add(lblTitApPat, java.awt.BorderLayout.NORTH);
        txtApPat.setFont(views.VtnAdministrador.TEXTO);
        txtApPat.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtApPat.setMinimumSize(new java.awt.Dimension(120, 40));
        txtApPat.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaApPat.add(txtApPat, java.awt.BorderLayout.CENTER);

        lblErrApPat.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrApPat.setForeground(views.VtnAdministrador.ROJO);
        lblErrApPat.setText(" ");
        pnlCeldaApPat.add(lblErrApPat, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 8);
        cuerpo.add(pnlCeldaApPat, gridBagConstraints);

        pnlCeldaApMat.setOpaque(false);
        pnlCeldaApMat.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitApMat.setText("APELLIDO MATERNO (OPCIONAL)");
        lblTitApMat.setLabelFor(txtApMat);
        pnlCeldaApMat.add(lblTitApMat, java.awt.BorderLayout.NORTH);
        txtApMat.setFont(views.VtnAdministrador.TEXTO);
        txtApMat.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtApMat.setMinimumSize(new java.awt.Dimension(120, 40));
        txtApMat.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaApMat.add(txtApMat, java.awt.BorderLayout.CENTER);

        lblErrApMat.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrApMat.setForeground(views.VtnAdministrador.ROJO);
        lblErrApMat.setText(" ");
        pnlCeldaApMat.add(lblErrApMat, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 3;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 8, 4, 0);
        cuerpo.add(pnlCeldaApMat, gridBagConstraints);

        pnlCeldaSexo.setOpaque(false);
        pnlCeldaSexo.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitSexo.setText("SEXO");
        lblTitSexo.setLabelFor(cmbSexo);
        pnlCeldaSexo.add(lblTitSexo, java.awt.BorderLayout.NORTH);
        cmbSexo.setMinimumSize(new java.awt.Dimension(120, 40));
        cmbSexo.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaSexo.add(cmbSexo, java.awt.BorderLayout.CENTER);

        lblErrSexo.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrSexo.setForeground(views.VtnAdministrador.ROJO);
        lblErrSexo.setText(" ");
        pnlCeldaSexo.add(lblErrSexo, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 8);
        cuerpo.add(pnlCeldaSexo, gridBagConstraints);

        pnlCeldaCorreo.setOpaque(false);
        pnlCeldaCorreo.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitCorreo.setText("CORREO ELECTRÓNICO");
        lblTitCorreo.setLabelFor(txtCorreo);
        pnlCeldaCorreo.add(lblTitCorreo, java.awt.BorderLayout.NORTH);
        txtCorreo.setFont(views.VtnAdministrador.TEXTO);
        txtCorreo.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtCorreo.setMinimumSize(new java.awt.Dimension(120, 40));
        txtCorreo.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaCorreo.add(txtCorreo, java.awt.BorderLayout.CENTER);

        lblErrCorreo.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrCorreo.setForeground(views.VtnAdministrador.ROJO);
        lblErrCorreo.setText(" ");
        pnlCeldaCorreo.add(lblErrCorreo, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 4;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 8, 4, 0);
        cuerpo.add(pnlCeldaCorreo, gridBagConstraints);

        lblSeccionDomicilio.setForeground(java.awt.Color.WHITE);
        lblSeccionDomicilio.setIconTextGap(10);
        lblSeccionDomicilio.setText("DOMICILIO");
        estilos.Estilos.icono(lblSeccionDomicilio, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.HOME, 17);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 5;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(14, 0, 10, 0);
        cuerpo.add(lblSeccionDomicilio, gridBagConstraints);

        pnlCeldaCalle.setOpaque(false);
        pnlCeldaCalle.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitCalle.setText("CALLE Y NÚMERO");
        lblTitCalle.setLabelFor(txtCalle);
        pnlCeldaCalle.add(lblTitCalle, java.awt.BorderLayout.NORTH);
        txtCalle.setFont(views.VtnAdministrador.TEXTO);
        txtCalle.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtCalle.setMinimumSize(new java.awt.Dimension(120, 40));
        txtCalle.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaCalle.add(txtCalle, java.awt.BorderLayout.CENTER);

        lblErrCalle.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrCalle.setForeground(views.VtnAdministrador.ROJO);
        lblErrCalle.setText(" ");
        pnlCeldaCalle.add(lblErrCalle, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 6;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 8);
        cuerpo.add(pnlCeldaCalle, gridBagConstraints);

        pnlCeldaCp.setOpaque(false);
        pnlCeldaCp.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitCp.setText("CÓDIGO POSTAL");
        lblTitCp.setLabelFor(txtCp);
        pnlCeldaCp.add(lblTitCp, java.awt.BorderLayout.NORTH);
        txtCp.setFont(views.VtnAdministrador.TEXTO);
        txtCp.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtCp.setMinimumSize(new java.awt.Dimension(120, 40));
        txtCp.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaCp.add(txtCp, java.awt.BorderLayout.CENTER);

        lblErrCp.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrCp.setForeground(views.VtnAdministrador.ROJO);
        lblErrCp.setText(" ");
        pnlCeldaCp.add(lblErrCp, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 6;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 8, 4, 0);
        cuerpo.add(pnlCeldaCp, gridBagConstraints);

        lblSeccionAcademicos.setForeground(java.awt.Color.WHITE);
        lblSeccionAcademicos.setIconTextGap(10);
        lblSeccionAcademicos.setText("DATOS ACADÉMICOS");
        estilos.Estilos.icono(lblSeccionAcademicos, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.GRADUATION_CAP, 17);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 7;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(14, 0, 10, 0);
        cuerpo.add(lblSeccionAcademicos, gridBagConstraints);

        pnlCeldaCarrera.setOpaque(false);
        pnlCeldaCarrera.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitCarrera.setText("CARRERA");
        lblTitCarrera.setLabelFor(cmbCarrera);
        pnlCeldaCarrera.add(lblTitCarrera, java.awt.BorderLayout.NORTH);
        cmbCarrera.setMinimumSize(new java.awt.Dimension(120, 40));
        cmbCarrera.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaCarrera.add(cmbCarrera, java.awt.BorderLayout.CENTER);

        lblErrCarrera.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrCarrera.setForeground(views.VtnAdministrador.ROJO);
        lblErrCarrera.setText(" ");
        pnlCeldaCarrera.add(lblErrCarrera, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 8;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 0);
        cuerpo.add(pnlCeldaCarrera, gridBagConstraints);

        pnlCeldaSemestre.setOpaque(false);
        pnlCeldaSemestre.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitSemestre.setText("SEMESTRE");
        lblTitSemestre.setLabelFor(cmbSemestre);
        pnlCeldaSemestre.add(lblTitSemestre, java.awt.BorderLayout.NORTH);
        cmbSemestre.setModel(new javax.swing.DefaultComboBoxModel<>(new String[] { "Elige el semestre", "1° semestre", "2° semestre", "3° semestre", "4° semestre", "5° semestre", "6° semestre", "7° semestre", "8° semestre", "9° semestre", "10° semestre", "11° semestre", "12° semestre" }));
        cmbSemestre.setMaximumRowCount(12);
        cmbSemestre.setMinimumSize(new java.awt.Dimension(120, 40));
        cmbSemestre.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaSemestre.add(cmbSemestre, java.awt.BorderLayout.CENTER);

        lblErrSemestre.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrSemestre.setForeground(views.VtnAdministrador.ROJO);
        lblErrSemestre.setText(" ");
        pnlCeldaSemestre.add(lblErrSemestre, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 9;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 8);
        cuerpo.add(pnlCeldaSemestre, gridBagConstraints);

        pnlCeldaPromedio.setOpaque(false);
        pnlCeldaPromedio.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitPromedio.setText("PROMEDIO (0 A 10)");
        lblTitPromedio.setLabelFor(txtPromedio);
        pnlCeldaPromedio.add(lblTitPromedio, java.awt.BorderLayout.NORTH);
        txtPromedio.setFont(views.VtnAdministrador.TEXTO);
        txtPromedio.setDisabledTextColor(views.VtnAdministrador.INACTIVO);
        txtPromedio.setMinimumSize(new java.awt.Dimension(120, 40));
        txtPromedio.setPreferredSize(new java.awt.Dimension(200, 40));
        pnlCeldaPromedio.add(txtPromedio, java.awt.BorderLayout.CENTER);

        lblErrPromedio.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrPromedio.setForeground(views.VtnAdministrador.ROJO);
        lblErrPromedio.setText(" ");
        pnlCeldaPromedio.add(lblErrPromedio, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 1;
        gridBagConstraints.gridy = 9;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 8, 4, 0);
        cuerpo.add(pnlCeldaPromedio, gridBagConstraints);

        pnlCeldaMaterias.setOpaque(false);
        pnlCeldaMaterias.setLayout(new java.awt.BorderLayout(0, 4));

        lblTitMaterias.setText("MATERIAS QUE CURSA (MARCA UNA O MÁS)");
        lblTitMaterias.setLabelFor(spMaterias);
        pnlCeldaMaterias.add(lblTitMaterias, java.awt.BorderLayout.NORTH);
        spMaterias.setToolTipText("Marca con un clic todas las materias que cursa");
        spMaterias.setPreferredSize(new java.awt.Dimension(0, 120));
        spMaterias.getVerticalScrollBar().setUnitIncrement(16);

        pnlMateriasFondo.setBackground(estilos.Estilos.CREMA_CLARO);
        pnlMateriasFondo.setLayout(new java.awt.BorderLayout());

        panelMaterias.setBackground(estilos.Estilos.CREMA_CLARO);
        panelMaterias.setBorder(javax.swing.BorderFactory.createEmptyBorder(10, 12, 10, 12));
        // las casillas de materias se agregan en prepararCampos() (salen del catálogo)
        panelMaterias.setLayout(new java.awt.GridLayout(0, 2, 12, 6));
        pnlMateriasFondo.add(panelMaterias, java.awt.BorderLayout.NORTH);

        spMaterias.setViewportView(pnlMateriasFondo);
        pnlCeldaMaterias.add(spMaterias, java.awt.BorderLayout.CENTER);

        lblErrMaterias.setFont(views.VtnAdministrador.FUENTE_ERROR);
        lblErrMaterias.setForeground(views.VtnAdministrador.ROJO);
        lblErrMaterias.setText(" ");
        pnlCeldaMaterias.add(lblErrMaterias, java.awt.BorderLayout.SOUTH);

        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridx = 0;
        gridBagConstraints.gridy = 10;
        gridBagConstraints.gridwidth = 2;
        gridBagConstraints.fill = java.awt.GridBagConstraints.HORIZONTAL;
        gridBagConstraints.anchor = java.awt.GridBagConstraints.NORTHWEST;
        gridBagConstraints.weightx = 1.0;
        gridBagConstraints.insets = new java.awt.Insets(0, 0, 4, 0);
        cuerpo.add(pnlCeldaMaterias, gridBagConstraints);
        gridBagConstraints = new java.awt.GridBagConstraints();
        gridBagConstraints.gridy = 11;
        gridBagConstraints.weighty = 1.0;
        cuerpo.add(rellenoCuerpo, gridBagConstraints);

        pnlAjustable.add(cuerpo, java.awt.BorderLayout.CENTER);

        scroll.setViewportView(pnlAjustable);

        add(scroll, java.awt.BorderLayout.CENTER);

        pnlPie.setBackground(estilos.Estilos.CREMA);
        pnlPie.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createMatteBorder(2, 0, 0, 0, estilos.Estilos.NEGRO), javax.swing.BorderFactory.createEmptyBorder(10, 16, 10, 16)));
        pnlPie.setLayout(new java.awt.BorderLayout(12, 0));

        lblResumen.setFont(views.VtnAdministrador.TEXTO);
        lblResumen.setForeground(estilos.Estilos.AZUL_OSCURO);
        lblResumen.setText(" ");
        pnlPie.add(lblResumen, java.awt.BorderLayout.CENTER);

        pnlBotones.setOpaque(false);
        pnlBotones.setLayout(new java.awt.FlowLayout(java.awt.FlowLayout.RIGHT, 10, 0));

        btnRestablecer.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 19));
        btnRestablecer.setIconTextGap(8);
        btnRestablecer.setText("Deshacer cambios");
        btnRestablecer.setToolTipText("Volver a los datos como están guardados");
        btnRestablecer.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(6, 14, 6, 14)));
        estilos.Estilos.icono(btnRestablecer, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.UNDO, 16);
        btnRestablecer.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnRestablecerActionPerformed(evt);
            }
        });
        pnlBotones.add(btnRestablecer);

        btnCancelar.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 19));
        btnCancelar.setIconTextGap(8);
        btnCancelar.setText("Cancelar");
        btnCancelar.setToolTipText("Salir sin guardar (Esc)");
        btnCancelar.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(6, 14, 6, 14)));
        estilos.Estilos.icono(btnCancelar, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.TIMES, 16);
        btnCancelar.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnCancelarActionPerformed(evt);
            }
        });
        pnlBotones.add(btnCancelar);

        btnGuardar.setFont(estilos.Estilos.fuente(java.awt.Font.PLAIN, 19));
        btnGuardar.setIconTextGap(8);
        btnGuardar.setText("Guardar cambios");
        btnGuardar.setToolTipText("Guardar los cambios (Enter)");
        btnGuardar.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createLineBorder(estilos.Estilos.NEGRO, 2), javax.swing.BorderFactory.createEmptyBorder(6, 14, 6, 14)));
        estilos.Estilos.icono(btnGuardar, org.kordamp.ikonli.fontawesome5.FontAwesomeSolid.SAVE, 16);
        btnGuardar.addActionListener(new java.awt.event.ActionListener()
        {
            public void actionPerformed(java.awt.event.ActionEvent evt)
            {
                btnGuardarActionPerformed(evt);
            }
        });
        pnlBotones.add(btnGuardar);

        pnlPie.add(pnlBotones, java.awt.BorderLayout.EAST);

        add(pnlPie, java.awt.BorderLayout.SOUTH);
    }// </editor-fold>//GEN-END:initComponents

    private void btnIrPersonalesActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnIrPersonalesActionPerformed
    {//GEN-HEADEREND:event_btnIrPersonalesActionPerformed
        irASeccion(lblSeccionPersonales, txtNombre);
    }//GEN-LAST:event_btnIrPersonalesActionPerformed

    private void btnIrDomicilioActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnIrDomicilioActionPerformed
    {//GEN-HEADEREND:event_btnIrDomicilioActionPerformed
        irASeccion(lblSeccionDomicilio, txtCalle);
    }//GEN-LAST:event_btnIrDomicilioActionPerformed

    private void btnIrAcademicosActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnIrAcademicosActionPerformed
    {//GEN-HEADEREND:event_btnIrAcademicosActionPerformed
        irASeccion(lblSeccionAcademicos, cmbCarrera);
    }//GEN-LAST:event_btnIrAcademicosActionPerformed

    private void btnRestablecerActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnRestablecerActionPerformed
    {//GEN-HEADEREND:event_btnRestablecerActionPerformed
        llenar(original);
        actualizarResumen();
        enfocar();
    }//GEN-LAST:event_btnRestablecerActionPerformed

    private void btnCancelarActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnCancelarActionPerformed
    {//GEN-HEADEREND:event_btnCancelarActionPerformed
        pedirCerrar();
    }//GEN-LAST:event_btnCancelarActionPerformed

    private void btnGuardarActionPerformed(java.awt.event.ActionEvent evt)//GEN-FIRST:event_btnGuardarActionPerformed
    {//GEN-HEADEREND:event_btnGuardarActionPerformed
        if (guardando)
        {
            return;
        }
        if (cambios(original).isEmpty())
        {
            JOptionPane.showMessageDialog(this, "Todavía no has cambiado ningún dato.\n"
                    + "Modifica lo que necesites y después pulsa «Guardar cambios».\n"
                    + "Si no quieres cambiar nada, pulsa «Cancelar».",
                    "Sin cambios", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        // de arriba hacia abajo; se detiene en el primer error (el cursor va ahí)
        limpiarErrores();
        String nombre = VtnAdministrador.limpio(txtNombre.getText());
        String apPat = VtnAdministrador.limpio(txtApPat.getText());
        String apMat = VtnAdministrador.limpio(txtApMat.getText());
        Date fecha = dcNacimiento.getDate();
        String correo = txtCorreo.getText().trim();

        if (ValidadorAlumno.esVacio(nombre))
        {
            marcarError(txtNombre, "Escribe el nombre (solo letras)");
            return;
        }
        if (!ValidadorAlumno.nombreValido(nombre))
        {
            marcarError(txtNombre, "Solo letras y espacios (sin números ni signos)");
            return;
        }
        if (!ValidadorAlumno.largoValido(nombre, 50))
        {
            marcarError(txtNombre, "Máximo 50 letras");
            return;
        }
        if (ValidadorAlumno.esVacio(apPat))
        {
            marcarError(txtApPat, "Escribe el apellido paterno (solo letras)");
            return;
        }
        if (!ValidadorAlumno.nombreValido(apPat))
        {
            marcarError(txtApPat, "Solo letras y espacios (sin números ni signos)");
            return;
        }
        if (!ValidadorAlumno.largoValido(apPat, 50))
        {
            marcarError(txtApPat, "Máximo 50 letras");
            return;
        }
        if (!ValidadorAlumno.esVacio(apMat) && !ValidadorAlumno.nombreValido(apMat))
        {
            marcarError(txtApMat, "Solo letras y espacios (sin números ni signos)");
            return;
        }
        if (!ValidadorAlumno.largoValido(apMat, 50))
        {
            marcarError(txtApMat, "Máximo 50 letras");
            return;
        }
        if (ValidadorAlumno.fechaVacia(fecha))
        {
            marcarError(dcNacimiento, "Elige la fecha en el calendario");
            return;
        }
        if (ValidadorAlumno.fechaFutura(fecha))
        {
            marcarError(dcNacimiento, "La fecha no puede ser después de hoy");
            return;
        }
        if (ValidadorAlumno.fechaPasada(fecha))
        {
            marcarError(dcNacimiento, "Revisa el año (debe ser después de 1950)");
            return;
        }
        if (ValidadorAlumno.muyJoven(fecha))
        {
            marcarError(dcNacimiento, "Debe tener al menos " + ValidadorAlumno.EDAD_MINIMA + " años");
            return;
        }
        if (ValidadorAlumno.seleccionCb(cmbSexo.getSelectedIndex()))
        {
            marcarError(cmbSexo, "Elige una opción de la lista");
            return;
        }
        if (ValidadorAlumno.esVacio(correo))
        {
            marcarError(txtCorreo, "Escribe el correo del alumno");
            return;
        }
        if (!ValidadorAlumno.correoValido(correo) || !ValidadorAlumno.largoValido(correo, 100))
        {
            marcarError(txtCorreo, "Así no es un correo. Ejemplo: luis.estrada@gmail.com");
            return;
        }
        String calle = VtnAdministrador.limpio(txtCalle.getText());
        String cp = txtCp.getText().trim();

        if (ValidadorAlumno.esVacio(calle))
        {
            marcarError(txtCalle, "Escribe la calle y el número de la casa");
            return;
        }
        if (!ValidadorAlumno.largoValido(calle, 100))
        {
            marcarError(txtCalle, "Máximo 100 caracteres");
            return;
        }
        if (!ValidadorAlumno.calleConNumero(calle))
        {
            marcarError(txtCalle, "Falta el número de la casa (ej. Av. Reforma 123, o S/N)");
            return;
        }
        if (ValidadorAlumno.esVacio(cp))
        {
            marcarError(txtCp, "Escribe el código postal");
            return;
        }
        if (!ValidadorAlumno.codigoPostalValido(cp))
        {
            marcarError(txtCp, "Deben ser 5 números (llevas " + cp.length() + ")");
            return;
        }
        String promedio = txtPromedio.getText();

        if (ValidadorAlumno.seleccionCb(cmbCarrera.getSelectedIndex()))
        {
            marcarError(cmbCarrera, "Elige una carrera de la lista");
            return;
        }
        if (ValidadorAlumno.seleccionCb(cmbSemestre.getSelectedIndex()))
        {
            marcarError(cmbSemestre, "Elige el semestre que cursa");
            return;
        }
        if (ValidadorAlumno.esVacio(promedio))
        {
            marcarError(txtPromedio, "Escribe el promedio");
            return;
        }
        if (ValidadorAlumno.promedioValido(promedio) == null)
        {
            marcarError(txtPromedio, "Debe ser un número de 0 a 10 (ej. 8.5)");
            return;
        }
        if (ValidadorAlumno.materiasVacias(materiasMarcadas()))
        {
            marcarError(spMaterias, "Marca al menos una materia");
            return;
        }

        Alumno editado = leer(original.getNo_control());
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
                        marcarError(txtCorreo, msg);
                        txtCorreo.requestFocusInWindow();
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
    }//GEN-LAST:event_btnGuardarActionPerformed

    /** Lleva la pantalla a una sección (queda arriba) y pone el cursor en su primer campo. */
    private void irASeccion(JComponent seccion, JComponent primerCampo)
    {
        Rectangle r = SwingUtilities.convertRectangle(seccion.getParent(), seccion.getBounds(), cuerpo);
        r.height = scroll.getViewport().getHeight(); // la sección queda arriba
        cuerpo.scrollRectToVisible(r);
        primerCampo.requestFocusInWindow();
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
        List<String> c = cambios(original);
        lblResumen.setText(c.isEmpty()
                ? "Sin cambios todavía. Modifica lo que necesites y pulsa «Guardar cambios»."
                : "<html><font color='#C27C0E'><b>" + c.size() + (c.size() == 1 ? " cambio" : " cambios")
                + " sin guardar:</b></font> " + String.join(", ", c) + "</html>");
        // "Deshacer cambios" solo aparece cuando hay algo que deshacer
        btnRestablecer.setVisible(!c.isEmpty());
    }

    /** Mientras se guarda: campos y botones bloqueados un momento, cursor de espera. */
    private void ocupado(boolean si)
    {
        guardando = si;
        setHabilitado(!si);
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

    public boolean pedirCerrar()
    {
        if (guardando)
        {
            JOptionPane.showMessageDialog(this, "Espera un momento: se están guardando los cambios.",
                    "Guardando", JOptionPane.INFORMATION_MESSAGE);
            return false;
        }
        List<String> c = cambios(original);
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

    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btnCancelar;
    private javax.swing.JButton btnGuardar;
    private javax.swing.JButton btnIrAcademicos;
    private javax.swing.JButton btnIrDomicilio;
    private javax.swing.JButton btnIrPersonales;
    private javax.swing.JButton btnRestablecer;
    private javax.swing.JComboBox<model.ItemCatalogo> cmbCarrera;
    private javax.swing.JComboBox<String> cmbSemestre;
    private javax.swing.JComboBox<model.Sexo> cmbSexo;
    private javax.swing.JPanel cuerpo;
    private com.toedter.calendar.JDateChooser dcNacimiento;
    private javax.swing.JLabel lblAyuda;
    private javax.swing.JLabel lblErrApMat;
    private javax.swing.JLabel lblErrApPat;
    private javax.swing.JLabel lblErrCalle;
    private javax.swing.JLabel lblErrCarrera;
    private javax.swing.JLabel lblErrCorreo;
    private javax.swing.JLabel lblErrCp;
    private javax.swing.JLabel lblErrMaterias;
    private javax.swing.JLabel lblErrNacimiento;
    private javax.swing.JLabel lblErrNombre;
    private javax.swing.JLabel lblErrPromedio;
    private javax.swing.JLabel lblErrSemestre;
    private javax.swing.JLabel lblErrSexo;
    private javax.swing.JLabel lblIr;
    private javax.swing.JLabel lblResumen;
    private javax.swing.JLabel lblSeccionAcademicos;
    private javax.swing.JLabel lblSeccionDomicilio;
    private javax.swing.JLabel lblSeccionPersonales;
    private javax.swing.JLabel lblSub;
    private javax.swing.JLabel lblTitApMat;
    private javax.swing.JLabel lblTitApPat;
    private javax.swing.JLabel lblTitCalle;
    private javax.swing.JLabel lblTitCarrera;
    private javax.swing.JLabel lblTitCorreo;
    private javax.swing.JLabel lblTitCp;
    private javax.swing.JLabel lblTitMaterias;
    private javax.swing.JLabel lblTitNacimiento;
    private javax.swing.JLabel lblTitNombre;
    private javax.swing.JLabel lblTitPromedio;
    private javax.swing.JLabel lblTitSemestre;
    private javax.swing.JLabel lblTitSexo;
    private javax.swing.JLabel lblTitulo;
    private javax.swing.JPanel panelMaterias;
    private javax.swing.JPanel pnlAjustable;
    private javax.swing.JPanel pnlBotones;
    private javax.swing.JPanel pnlCeldaApMat;
    private javax.swing.JPanel pnlCeldaApPat;
    private javax.swing.JPanel pnlCeldaCalle;
    private javax.swing.JPanel pnlCeldaCarrera;
    private javax.swing.JPanel pnlCeldaCorreo;
    private javax.swing.JPanel pnlCeldaCp;
    private javax.swing.JPanel pnlCeldaMaterias;
    private javax.swing.JPanel pnlCeldaNacimiento;
    private javax.swing.JPanel pnlCeldaNombre;
    private javax.swing.JPanel pnlCeldaPromedio;
    private javax.swing.JPanel pnlCeldaSemestre;
    private javax.swing.JPanel pnlCeldaSexo;
    private javax.swing.JPanel pnlEncabezado;
    private javax.swing.JPanel pnlMateriasFondo;
    private javax.swing.JPanel pnlPie;
    private javax.swing.JPanel pnlSaltos;
    private javax.swing.JPanel pnlTextos;
    private javax.swing.Box.Filler rellenoCuerpo;
    private javax.swing.JScrollPane scroll;
    private javax.swing.JScrollPane spMaterias;
    private javax.swing.JTextField txtApMat;
    private javax.swing.JTextField txtApPat;
    private javax.swing.JTextField txtCalle;
    private javax.swing.JTextField txtCorreo;
    private javax.swing.JTextField txtCp;
    private javax.swing.JTextField txtNombre;
    private javax.swing.JTextField txtPromedio;
    // End of variables declaration//GEN-END:variables
}
