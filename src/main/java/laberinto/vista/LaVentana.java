package laberinto.vista;

import laberinto.algoritmos.BFS;
import laberinto.algoritmos.BellmanFord;
import laberinto.algoritmos.OrdenTopologico;
import laberinto.algoritmos.Resultado;
import laberinto.modelo.Arista;
import laberinto.modelo.Laberinto;
import laberinto.modelo.Modo;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JScrollPane;
import javax.swing.JSeparator;
import javax.swing.border.Border;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.Timer;
import javax.swing.JComponent;
import javax.swing.SwingWorker;
import javax.swing.UIManager;
import javax.swing.plaf.basic.BasicButtonUI;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.Random;
import java.util.function.IntConsumer;

public class LaVentana extends JFrame {
    private static final int ESPACIADO = 8;
    private static final int MARGEN = 14;
    private static final int ANCHO_MENU = 298;
    private static final int ALTO_CONTROL = 28;
    private static final int TAMANO_SECCION = 20;
    private static final int TAMANO_MUESTRA = 11;
    private static final int ANCHO_INICIAL = 1100;
    private static final int ALTO_INICIAL = 780;
    private static final int ANCHO_MINIMO = 850;
    private static final int ALTO_MINIMO = 530;
    private static final int PASO_INICIAL_MS = 1000;
    private static final int PASO_MINIMO_MS = 100;
    private static final int PASO_MAXIMO_MS = 5000;
    // Coordenadas de origen y destino en la bitácora existente de Bellman-Ford.
    private static final Pattern RELAJACION = Pattern.compile(
            "^\\s*relaja \\((\\d+),(\\d+)\\) -> \\((\\d+),(\\d+)\\)");
    // mas o menos 30 de cada 100 celdas salen como pared
    private static final int PORCENTAJEPAREDES = 30;
    // estos numeros son la posicion de cada algoritmo dentro del combo asi en el switch
    // no andamos con numeros sueltos
    private static final int ALGORITMOBFS = 0;
    private static final int ALGORITMOBELLMANFORD = 1;
    private static final int ALGORITMOORDENTOPOLOGICO = 2;

    // los controles de arriba en el cuadro blanco, el spinner es el cuadrito con flechitas para elegir un numero
    // (valor inicial, minimo, maximo y de cuanto en cuanto sube)
    private final JSpinner spinnerFilas = new JSpinner(new SpinnerNumberModel(6, 1, 60, 1));
    private final JSpinner spinnerColumnas = new JSpinner(new SpinnerNumberModel(6, 2, 60, 1));
    private final JComboBox<Modo> comboTipoGrafo = new JComboBox<>(Modo.values());
    // lista desplegable con los 3 algoritmos que hicimos
    private final JComboBox<String> comboAlgoritmo = new JComboBox<>(new String[]{
            "BFS (¿hay camino?)",
            "Bellman-Ford (camino más corto)",
            "Orden topológico (Kahn)"});
    // aqui se elige desde que entrada empieza bellman-ford, se llena al generar el laberinto
    private final JComboBox<String> comboEntrada = new JComboBox<>();
    private final JButton botonGenerar = new JButton("Generar");
    private final JButton botonEjecutar = new JButton("Ejecutar");
    private final JButton botonPausa = new JButton("Pausar");
    private final JButton botonReiniciar = new JButton("Reiniciar");
    // si esta selecionada el algoritmo se muestra paso por paso si no se muestra el resultado de una vez
    private final JCheckBox casillaAnimar = new JCheckBox("Mostrar pasos", true);
    // lo que tarda cada paso de la animacion en milisegundos
    private final JSpinner spinnerVelocidad = new JSpinner(new SpinnerNumberModel(PASO_INICIAL_MS, PASO_MINIMO_MS, PASO_MAXIMO_MS, PASO_MINIMO_MS));
    // el texto que va explicando que esta haciendo el algoritmo en cada paso
    private final JLabel etiquetaEstado = new JLabel("Genera un laberinto para comenzar.");
    private final JLabel etiquetaResultado = new JLabel();
    // el panel que dibuja el laberinto
    private final PanelLaberinto panelLaberinto = new PanelLaberinto();

    // el laberinto actual, es null hasta que se le da click a generar
    private Laberinto laberinto;
    // los nodos que son entrada, van en el mismo orden que salen en el combo de entrada
    private List<Integer> nodosEntrada = List.of();
    // el reloj que va avanzando la animacion paso por paso
    private Timer temporizador;
    private SwingWorker<Resultado, Void> calculoEnCurso;
    private long proximoPaso;
    private int esperaRestante;
    private boolean pausada;

    // aqui se arma toda la ventana se crean los paneles, se acomodan los controles
    // y se conectan los botones con lo que deben hacer
    public LaVentana() {
        super("Laberinto con grafos");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        // panel de fondo que contiene todo, con un margen de 8 para que nada quede pegado al borde
        JPanel panelRaiz = new JPanel(new BorderLayout(ESPACIADO, ESPACIADO));
        panelRaiz.setBackground(PaletaTemplo.FONDO);
        panelRaiz.setBorder(BorderFactory.createEmptyBorder(ESPACIADO, ESPACIADO, ESPACIADO, ESPACIADO));
        setContentPane(panelRaiz);

        List.of(spinnerFilas, spinnerColumnas, comboTipoGrafo, botonGenerar, comboAlgoritmo,
                comboEntrada, casillaAnimar, spinnerVelocidad, botonEjecutar, botonPausa, botonReiniciar)
                .forEach(this::estilizarControl);

        JPanel menu = new JPanel(new BorderLayout());
        menu.setBackground(PaletaTemplo.PANEL);
        menu.setBorder(bordePanel());

        JPanel opciones = new JPanel();
        opciones.setLayout(new BoxLayout(opciones, BoxLayout.Y_AXIS));
        opciones.setBackground(PaletaTemplo.PANEL);
        opciones.setBorder(BorderFactory.createEmptyBorder(MARGEN, MARGEN, MARGEN, MARGEN));

        JPanel configuracion = crearSeccion("Configuración");
        agregarFila(configuracion, crearPareja(campo("Filas", spinnerFilas), campo("Columnas", spinnerColumnas)));
        agregarFila(configuracion, campo("Tipo de grafo", comboTipoGrafo));
        agregarFila(configuracion, botonGenerar);
        opciones.add(configuracion);
        opciones.add(Box.createVerticalStrut(MARGEN));

        JPanel ejecucion = crearSeccion("Ejecución");
        agregarFila(ejecucion, campo("Algoritmo", comboAlgoritmo));
        agregarFila(ejecucion, campo("Entrada", comboEntrada));
        casillaAnimar.setOpaque(false);
        agregarFila(ejecucion, casillaAnimar);
        agregarFila(ejecucion, campo("Tiempo por paso (ms)", spinnerVelocidad));
        agregarFila(ejecucion, botonEjecutar);
        agregarFila(ejecucion, crearPareja(botonPausa, botonReiniciar));
        opciones.add(ejecucion);
        opciones.add(Box.createVerticalGlue());

        JScrollPane desplazamiento = new JScrollPane(opciones, JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,
                JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        desplazamiento.setBorder(BorderFactory.createEmptyBorder());
        desplazamiento.getVerticalScrollBar().setUnitIncrement(ESPACIADO * 2);
        desplazamiento.getVerticalScrollBar().setBackground(PaletaTemplo.PANEL);
        menu.setPreferredSize(new Dimension(ANCHO_MENU, 1));
        menu.add(desplazamiento, BorderLayout.CENTER);

        JPanel vistaPrincipal = new JPanel(new BorderLayout(0, ESPACIADO));
        vistaPrincipal.setOpaque(false);
        vistaPrincipal.add(panelLaberinto, BorderLayout.CENTER);
        vistaPrincipal.add(crearPie(), BorderLayout.SOUTH);
        panelRaiz.add(menu, BorderLayout.WEST);
        panelRaiz.add(vistaPrincipal, BorderLayout.CENTER);

        // aqui se conectan los botones con sus metodos
        botonGenerar.addActionListener(evento -> generarLaberinto());
        botonEjecutar.addActionListener(evento -> ejecutarAlgoritmo());
        botonPausa.addActionListener(evento -> alternarPausa());
        botonReiniciar.addActionListener(evento -> {
            detenerAnimacion();
            panelLaberinto.limpiarResultados();
            etiquetaResultado.setVisible(false);
            etiquetaEstado.setText("Ejecución reiniciada. El laberinto está listo.");
        });
        // el combo de entrada ya sirve con los 3 algoritmos, porque el hada siempre sale de esa entrada
        // al iniciar todavia no hay laberinto, entonces la entrada y el boton de ejecutar empiezan apagados
        comboEntrada.setEnabled(false);
        botonEjecutar.setEnabled(false);
        botonPausa.setEnabled(false);
        botonReiniciar.setEnabled(false);

        // tamaño de la ventana, el minimo es para que no se aplasten los controles
        // y al final se centra en la pantalla
        setSize(ANCHO_INICIAL, ALTO_INICIAL);
        setMinimumSize(new Dimension(ANCHO_MINIMO, ALTO_MINIMO));
        setLocationRelativeTo(null);
    }

    private Border bordePanel() {
        return BorderFactory.createLineBorder(PaletaTemplo.BORDE);
    }

    private JPanel crearSeccion(String titulo) {
        JPanel seccion = new JPanel();
        seccion.setLayout(new BoxLayout(seccion, BoxLayout.Y_AXIS));
        seccion.setAlignmentX(Component.LEFT_ALIGNMENT);
        seccion.setOpaque(false);
        seccion.setBorder(BorderFactory.createCompoundBorder(bordePanel(),
                BorderFactory.createEmptyBorder(ESPACIADO, MARGEN, MARGEN, MARGEN)));

        JLabel cabecera = new JLabel(titulo);
        cabecera.setFont(new Font(Font.SERIF, Font.BOLD, TAMANO_SECCION));
        cabecera.setForeground(PaletaTemplo.SALIDA);
        cabecera.setAlignmentX(Component.LEFT_ALIGNMENT);
        seccion.add(cabecera);
        seccion.add(Box.createVerticalStrut(ESPACIADO));
        JSeparator separador = new JSeparator();
        separador.setForeground(PaletaTemplo.BORDE);
        separador.setAlignmentX(Component.LEFT_ALIGNMENT);
        separador.setMaximumSize(new Dimension(Integer.MAX_VALUE, 1));
        seccion.add(separador);
        return seccion;
    }

    private void agregarFila(JPanel seccion, JComponent componente) {
        seccion.add(Box.createVerticalStrut(ESPACIADO));
        componente.setAlignmentX(Component.LEFT_ALIGNMENT);
        componente.setMaximumSize(new Dimension(Integer.MAX_VALUE, componente.getPreferredSize().height));
        seccion.add(componente);
    }

    private JPanel campo(String nombre, JComponent control) {
        JPanel grupo = new JPanel(new BorderLayout(0, ESPACIADO / 2));
        grupo.setOpaque(false);
        JLabel etiqueta = new JLabel(nombre);
        etiqueta.setForeground(PaletaTemplo.TEXTO);
        etiqueta.setLabelFor(control);
        grupo.add(etiqueta, BorderLayout.NORTH);
        grupo.add(control, BorderLayout.CENTER);
        return grupo;
    }

    private JPanel crearPareja(JComponent primero, JComponent segundo) {
        JPanel fila = new JPanel(new GridLayout(1, 2, ESPACIADO, 0));
        fila.setOpaque(false);
        fila.add(primero);
        fila.add(segundo);
        return fila;
    }

    private JPanel crearPie() {
        JPanel pie = new JPanel(new BorderLayout(0, ESPACIADO));
        pie.setBackground(PaletaTemplo.PANEL);
        pie.setBorder(BorderFactory.createCompoundBorder(bordePanel(),
                BorderFactory.createEmptyBorder(ESPACIADO, MARGEN, ESPACIADO, MARGEN)));

        JPanel resumen = new JPanel(new BorderLayout(MARGEN, 0));
        resumen.setOpaque(false);
        etiquetaResultado.setFont(new Font(Font.SERIF, Font.BOLD, TAMANO_SECCION - 2));
        etiquetaResultado.setForeground(PaletaTemplo.SALIDA);
        etiquetaResultado.setVisible(false);
        resumen.add(etiquetaResultado, BorderLayout.WEST);
        etiquetaEstado.setForeground(PaletaTemplo.TEXTO);
        etiquetaEstado.addPropertyChangeListener("text",
                evento -> etiquetaEstado.setToolTipText(etiquetaEstado.getText()));
        resumen.add(etiquetaEstado, BorderLayout.CENTER);
        pie.add(resumen, BorderLayout.NORTH);

        JPanel leyenda = new JPanel(new FlowLayout(FlowLayout.LEFT, ESPACIADO, ESPACIADO / 2));
        leyenda.setOpaque(false);
        leyenda.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, PaletaTemplo.BORDE));
        agregarEstado(leyenda, "Explorado", PaletaTemplo.VISITADO);
        agregarEstado(leyenda, "Activo", PaletaTemplo.BORDE_ACTUAL);
        agregarEstado(leyenda, "Vecino", PaletaTemplo.RELAJACION);
        agregarEstado(leyenda, "Ruta", PaletaTemplo.TRAZO_RUTA);
        agregarEstado(leyenda, "Peso negativo", PaletaTemplo.PESO_NEGATIVO);
        pie.add(leyenda, BorderLayout.CENTER);
        return pie;
    }

    private void agregarEstado(JPanel leyenda, String texto, Color color) {
        JPanel estado = new JPanel(new BorderLayout(ESPACIADO / 2, 0));
        estado.setOpaque(false);
        JLabel etiqueta = new JLabel(texto);
        etiqueta.setForeground(PaletaTemplo.TEXTO);
        JPanel muestra = new JPanel();
        muestra.setBackground(new Color(color.getRGB() & 0xFFFFFF));
        muestra.setPreferredSize(new Dimension(TAMANO_MUESTRA, TAMANO_MUESTRA));
        JPanel centro = new JPanel(new GridBagLayout());
        centro.setOpaque(false);
        centro.add(muestra);
        estado.add(centro, BorderLayout.WEST);
        estado.add(etiqueta, BorderLayout.CENTER);
        leyenda.add(estado);
    }

    private void mostrarRutaTerminada(String metrica, String detalle, int entrada, int salida) {
        etiquetaResultado.setText(metrica);
        etiquetaResultado.setVisible(true);
        etiquetaEstado.setText(detalle + " · Entrada " + laberinto.etiqueta(entrada)
                + " → Salida " + laberinto.etiqueta(salida));
    }

    private void estilizarControl(JComponent control) {
        control.setForeground(PaletaTemplo.TEXTO);
        control.setBackground(PaletaTemplo.CONTROL);
        if (control instanceof JButton boton) {
            estilizarBoton(boton);
        } else if (control instanceof JSpinner spinner
                && spinner.getEditor() instanceof JSpinner.DefaultEditor editor) {
            var campo = editor.getTextField();
            campo.setBackground(PaletaTemplo.CONTROL);
            campo.setForeground(PaletaTemplo.TEXTO);
            campo.setCaretColor(PaletaTemplo.TEXTO);
            spinner.setBorder(bordePanel());
        } else if (control instanceof JComboBox<?> selector) {
            selector.setBorder(bordePanel());
            selector.setOpaque(true);
        }
        if (control instanceof JSpinner || control instanceof JComboBox<?>) {
            var tamano = control.getPreferredSize();
            control.setPreferredSize(new Dimension(tamano.width, ALTO_CONTROL));
        }
    }

    private void estilizarBoton(JButton boton) {
        boolean principal = boton == botonEjecutar;
        boton.setUI(new BasicButtonUI());
        boton.setOpaque(true);
        boton.setRolloverEnabled(true);
        boton.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        boton.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(PaletaTemplo.BORDE_PLACA),
                BorderFactory.createEmptyBorder(ESPACIADO, ESPACIADO, ESPACIADO, ESPACIADO)));
        boton.getModel().addChangeListener(evento -> actualizarBoton(boton, principal));
        actualizarBoton(boton, principal);
    }

    private void actualizarBoton(JButton boton, boolean principal) {
        boolean activo = boton.isEnabled();
        boolean hover = activo && boton.getModel().isRollover();
        if (principal && activo) {
            boton.setBackground(hover ? PaletaTemplo.TEXTO : PaletaTemplo.SALIDA);
            boton.setForeground(PaletaTemplo.FONDO);
        } else {
            boton.setBackground(hover ? PaletaTemplo.RESALTADO : PaletaTemplo.CONTROL);
            boton.setForeground(PaletaTemplo.TEXTO);
        }
    }

    static void prepararEstilos() {
        UIManager.put("ComboBox.background", PaletaTemplo.CONTROL);
        UIManager.put("ComboBox.foreground", PaletaTemplo.TEXTO);
        UIManager.put("ComboBox.selectionBackground", PaletaTemplo.RESALTADO);
        UIManager.put("ComboBox.selectionForeground", PaletaTemplo.TEXTO);
        UIManager.put("ComboBox.disabledForeground", PaletaTemplo.DESACTIVADO);
        UIManager.put("Button.disabledText", PaletaTemplo.DESACTIVADO);
        UIManager.put("List.background", PaletaTemplo.CONTROL);
        UIManager.put("List.foreground", PaletaTemplo.TEXTO);
        UIManager.put("control", PaletaTemplo.CONTROL);
    }

    // esto pasa cuando se le da click a generar se crea un laberinto nuevo con las medidas
    // que se eligieron, se le arma el grafo y se manda a dibujar
    private void generarLaberinto() {
        // primero se frena cualquier animacion que estuviera corriendo
        detenerAnimacion();
        int filas = (Integer) spinnerFilas.getValue();
        int columnas = (Integer) spinnerColumnas.getValue();

        // se crea el laberinto con paredes al azar y luego se le arma el grafo segun el tipo que se eligio
        laberinto = new Laberinto(filas, columnas, PORCENTAJEPAREDES, new Random());
        laberinto.construirGrafo((Modo) comboTipoGrafo.getSelectedItem());
        panelLaberinto.setLaberinto(laberinto);

        // se vuelve a llenar el combo con las entradas del laberinto nuevo, se muestran como fila,columna
        nodosEntrada = laberinto.entradas();
        comboEntrada.removeAllItems();
        for (int nodoEntrada : nodosEntrada) {
            comboEntrada.addItem(laberinto.etiqueta(nodoEntrada));
        }
        // ya hay laberinto entonces ya se puede ejecutar y tambien se borra el mensaje de antes
        botonEjecutar.setEnabled(true);
        botonReiniciar.setEnabled(true);
        comboEntrada.setEnabled(true);
        etiquetaResultado.setVisible(false);
        etiquetaEstado.setText("Laberinto listo · " + filas + " × " + columnas
                + " · " + laberinto.numActivos() + " vértices transitables");
    }

    // se le da click a ejecutar se limpia lo que se dibujo antes y se manda llamar el algoritmo
    // que este elegido en el combo
    private void ejecutarAlgoritmo() {
        detenerAnimacion();
        panelLaberinto.limpiarResultados();
        etiquetaResultado.setVisible(false);
        switch (comboAlgoritmo.getSelectedIndex()) {
            case ALGORITMOBFS -> ejecutarBfs();
            case ALGORITMOBELLMANFORD -> ejecutarBellmanFord();
            case ALGORITMOORDENTOPOLOGICO -> ejecutarOrdenTopologico();
        }
    }

    private void detenerAnimacion() {
        if (calculoEnCurso != null) {
            calculoEnCurso.cancel(true);
            calculoEnCurso = null;
        }
        if (temporizador != null) {
            temporizador.stop();
            temporizador = null;
        }
        pausada = false;
        botonPausa.setText("Pausar");
        botonPausa.setEnabled(false);
        panelLaberinto.setPausado(false);
        panelLaberinto.limpiarMarcas();
    }

    private int velocidad() {
        return (Integer) spinnerVelocidad.getValue();
    }

    private void alternarPausa() {
        if (temporizador == null) {
            return;
        }
        pausada = !pausada;
        panelLaberinto.setPausado(pausada);
        botonPausa.setText(pausada ? "Continuar" : "Pausar");
        if (pausada) {
            esperaRestante = (int) Math.max(0,
                    TimeUnit.NANOSECONDS.toMillis(proximoPaso - System.nanoTime()));
            temporizador.stop();
        } else {
            programarPaso(esperaRestante);
        }
    }

    private void programarPaso(int espera) {
        proximoPaso = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(espera);
        temporizador.setInitialDelay(espera);
        temporizador.restart();
    }

    // Cada paso toma la velocidad vigente. Pausar conserva el tiempo pendiente.
    private void animar(int totalPasos, IntConsumer accionPorPaso, Runnable accionFinal) {
        if (!casillaAnimar.isSelected() || totalPasos == 0) {
            accionFinal.run();
            return;
        }

        int[] pasoActual = {0};
        temporizador = new Timer(0, evento -> {
            if (pasoActual[0] == totalPasos) {
                detenerAnimacion();
                accionFinal.run();
                return;
            }
            accionPorPaso.accept(pasoActual[0]++);
            programarPaso(velocidad());
        });
        temporizador.setRepeats(false);
        botonPausa.setEnabled(true);
        programarPaso(0);
    }

    private void mostrarPasoDeRuta(List<Integer> ruta, int paso) {
        int destino = ruta.get(paso);
        int origen = ruta.get(Math.max(0, paso - 1));
        panelLaberinto.setRuta(ruta.subList(0, paso + 1));
        panelLaberinto.setActual(destino, List.of());
        panelLaberinto.caminar(origen, destino, velocidad());
    }

    // busca el camino mas corto entre dos celdas caminando por los pasillos, es un bfs chiquito
    // sobre la cuadricula y solo se usa para la animacion, para que el explorador camine y no brinque
    // se ignora el sentido de las flechas porque regresar por un pasillo tambien es caminar
    // solo se pasa por las celdas permitidas (las que el algoritmo ya conoce) y por la de llegada
    private List<Integer> caminoEntre(int desde, int hasta, Set<Integer> permitidas) {
        int[] anterior = new int[laberinto.filas() * laberinto.columnas()];
        Arrays.fill(anterior, -2); // -2 quiere decir que no se ha visitado
        anterior[desde] = -1;
        ArrayDeque<Integer> cola = new ArrayDeque<>();
        cola.add(desde);
        // arriba, abajo, izquierda y derecha
        int[] moverFila = {-1, 1, 0, 0};
        int[] moverColumna = {0, 0, -1, 1};
        while (!cola.isEmpty() && anterior[hasta] == -2) {
            int actual = cola.poll();
            for (int d = 0; d < 4; d++) {
                int fila = laberinto.fila(actual) + moverFila[d];
                int columna = laberinto.col(actual) + moverColumna[d];
                if (fila < 0 || fila >= laberinto.filas() || columna < 0 || columna >= laberinto.columnas()
                        || !laberinto.esLibre(fila, columna)) {
                    continue;
                }
                int vecino = laberinto.id(fila, columna);
                if (anterior[vecino] == -2 && (vecino == hasta || permitidas.contains(vecino))) {
                    anterior[vecino] = actual;
                    cola.add(vecino);
                }
            }
        }
        List<Integer> camino = new ArrayList<>();
        if (anterior[hasta] == -2) {
            // no deberia pasar, pero por si acaso no truena y solo va directo
            camino.add(desde);
            camino.add(hasta);
            return camino;
        }
        for (int celda = hasta; celda != -1; celda = anterior[celda]) {
            camino.addFirst(celda);
        }
        return camino;
    }

    // saca solo los numeros de nodo de los vecinos de un nodo pa pintarlos y ponerlos en el mensaje
    private List<Integer> obtenerVecinos(int nodo) {
        List<Integer> vecinos = new ArrayList<>();
        for (Arista arista : laberinto.grafo().vecinos(nodo)) {
            vecinos.add(arista.getDestino());
        }
        return vecinos;
    }

    // BFS solo dice si hay camino de alguna entrada a alguna salida, los pesos no cuentan
    // la animacion recorre las celdas en el orden en que las fue visitando
    private void ejecutarBfs() {
        // bfs ahora sale de la entrada elegida en el combo, si saliera de todas las entradas a la vez
        // el explorador tendria que brincar de una entrada a otra y eso es un teletransporte
        int entrada = nodosEntrada.get(comboEntrada.getSelectedIndex());
        BFS.Resultado resultado = new BFS().existeCamino(laberinto, entrada);
        List<Integer> ordenDeVisita = resultado.getOrdenDeVisita();
        // la ruta ya reconstruida, celda por celda (si no hay camino viene vacia)
        List<Integer> ruta = resultado.getRuta();

        // aqui se arma toda la caminata del hada antes de animar, el muñeco se queda en la entrada
        // celdas.get(i) es la celda a la que se mueve en el paso i (siempre es vecina de la anterior)
        // procesados.get(i) es cuantos nodos de ordenDeVisita ya se sacaron de la cola en ese paso
        List<Integer> celdas = new ArrayList<>();
        List<Integer> procesados = new ArrayList<>();
        // solo puede caminar por celdas que bfs ya conoce
        Set<Integer> conocidas = new HashSet<>();
        celdas.add(entrada);
        procesados.add(1);
        conocidas.add(entrada);
        for (int i = 1; i < ordenDeVisita.size(); i++) {
            int siguiente = ordenDeVisita.get(i);
            conocidas.add(siguiente);
            // si la siguiente celda de la cola esta lejos, el explorador regresa por donde vino hasta llegar
            List<Integer> camino = caminoEntre(celdas.getLast(), siguiente, conocidas);
            for (int k = 1; k < camino.size(); k++) {
                celdas.add(camino.get(k));
                // solo cuenta como procesada cuando ya llego a la celda
                procesados.add(k == camino.size() - 1 ? i + 1 : i);
            }
        }
        // el hada sale de la entrada a explorar y el muñeco se queda esperando ahi
        panelLaberinto.empezarExploracionConHada(entrada);

        // primero el hada explora y al final el muñeco recorre la ruta
        animar(celdas.size() + ruta.size(), paso -> {
            // segunda parte: el hada ya termino, desaparece y el muñeco recorre la ruta desde la entrada
            if (paso >= celdas.size()) {
                panelLaberinto.terminarExploracionConHada();
                int pasoRuta = paso - celdas.size();
                int celdaRuta = ruta.get(pasoRuta);
                panelLaberinto.setVisitados(ordenDeVisita);
                mostrarPasoDeRuta(ruta, pasoRuta);
                etiquetaEstado.setText("BFS: recorriendo el camino encontrado, paso " + (pasoRuta + 1)
                        + " de " + ruta.size() + " en " + laberinto.etiqueta(celdaRuta));
                return;
            }
            // el hada da un paso de una celda a su vecina, nunca brinca
            int celda = celdas.get(paso);
            int anterior = celdas.get(Math.max(0, paso - 1));
            panelLaberinto.caminar(anterior, celda, velocidad());

            // primera parte: el hada explorando
            int cuantos = procesados.get(paso);
            panelLaberinto.setVisitados(new ArrayList<>(ordenDeVisita.subList(0, cuantos)));
            boolean acabaDeLlegar = paso == 0 || cuantos != procesados.get(paso - 1);
            if (!acabaDeLlegar) {
                // va de camino a la siguiente celda de la cola
                panelLaberinto.setActual(celda, List.of());
                etiquetaEstado.setText("BFS: el hada va hacia " + laberinto.etiqueta(ordenDeVisita.get(cuantos))
                        + " (la siguiente de la cola) · va en " + laberinto.etiqueta(celda));
                return;
            }
            // llego: se marca la celda actual, se pintan sus vecinos
            // y de amarillo todo lo que ya se visito hasta ahora
            int nodoActual = celda;
            List<Integer> vecinos = obtenerVecinos(nodoActual);
            panelLaberinto.setActual(nodoActual, vecinos);
            etiquetaEstado.setText("BFS · " + cuantos + " vértices procesados · "
                    + laberinto.etiqueta(nodoActual) + " consulta a " + laberinto.lista(vecinos));
            // esto se hace al terminar la animacion: se pintan todos los visitados y si hubo camino se dibuja la ruta
        }, () -> {
            // si el hada seguia afuera (por ejemplo no hubo camino) aqui desaparece
            panelLaberinto.terminarExploracionConHada();
            panelLaberinto.setVisitados(ordenDeVisita);
            if (resultado.hayCamino()) {
                panelLaberinto.setRuta(resultado.getRuta());
                panelLaberinto.caminar(resultado.getSalida(), resultado.getSalida(), 0);
                mostrarRutaTerminada((resultado.getRuta().size() - 1) + " pasillos",
                        "BFS · ruta encontrada", resultado.getEntrada(), resultado.getSalida());
            } else {
                etiquetaEstado.setText("BFS: no hay camino hacia ninguna salida");
            }
        });
    }

    private void ejecutarBellmanFord() {
        int entrada = nodosEntrada.get(comboEntrada.getSelectedIndex());
        Laberinto tablero = laberinto;
        etiquetaEstado.setText("Bellman-Ford · calculando distancias…");
        calculoEnCurso = new SwingWorker<>() {
            @Override
            protected Resultado doInBackground() {
                return BellmanFord.resolverPorBellmanFord(tablero, entrada);
            }

            @Override
            protected void done() {
                // Si se generó otro tablero o se reinició, este resultado ya no se muestra.
                if (calculoEnCurso != this) {
                    return;
                }
                calculoEnCurso = null;
                try {
                    mostrarBellmanFord(get(), entrada);
                } catch (InterruptedException error) {
                    Thread.currentThread().interrupt();
                    etiquetaEstado.setText("Se interrumpió el cálculo de Bellman-Ford.");
                } catch (ExecutionException error) {
                    etiquetaEstado.setText("No se pudo calcular Bellman-Ford: " + error.getCause().getMessage());
                }
            }
        };
        calculoEnCurso.execute();
    }

    private void mostrarBellmanFord(Resultado resultado, int entrada) {
        var bitacora = resultado.pasos();
        var ruta = resultado.ruta();
        Set<Integer> explorados = new LinkedHashSet<>();
        explorados.add(entrada);
        // igual que en bfs, el hada explora y el muñeco espera en la entrada
        panelLaberinto.empezarExploracionConHada(entrada);
        if (casillaAnimar.isSelected()) {
            panelLaberinto.setVisitados(List.copyOf(explorados));
        }

        // igual que en bfs, primero se arma la caminata del hada para que no se teletransporte
        // celdas.get(i) es a donde camina en el paso i
        // lineas.get(i) es la linea de la bitacora que se muestra en ese paso, -1 si solo va caminando
        List<Integer> celdas = new ArrayList<>();
        List<Integer> lineas = new ArrayList<>();
        // solo camina por celdas que ya tienen distancia (o sea que ya se conocen)
        Set<Integer> conocidas = new HashSet<>();
        conocidas.add(entrada);
        int posicion = entrada;
        for (int i = 0; i < bitacora.size(); i++) {
            var relajacion = RELAJACION.matcher(bitacora.get(i).strip());
            if (relajacion.find()) {
                int origen = laberinto.id(Integer.parseInt(relajacion.group(1)) - 1,
                        Integer.parseInt(relajacion.group(2)) - 1);
                int destino = laberinto.id(Integer.parseInt(relajacion.group(3)) - 1,
                        Integer.parseInt(relajacion.group(4)) - 1);
                // camina hasta la celda de donde sale el pasillo que se va a relajar
                List<Integer> camino = caminoEntre(posicion, origen, conocidas);
                for (int k = 1; k < camino.size() - 1; k++) {
                    celdas.add(camino.get(k));
                    lineas.add(-1);
                }
                posicion = origen;
                conocidas.add(destino);
            }
            celdas.add(posicion);
            lineas.add(i);
        }

        animar(celdas.size() + ruta.size(), paso -> {
            // el hada termino, desaparece y el muñeco recorre la ruta optima desde la entrada
            if (paso >= celdas.size()) {
                panelLaberinto.terminarExploracionConHada();
                int pasoRuta = paso - celdas.size();
                mostrarPasoDeRuta(ruta, pasoRuta);
                etiquetaEstado.setText("Bellman-Ford · ruta óptima · paso " + (pasoRuta + 1)
                        + "/" + ruta.size() + " · costo " + resultado.costo());
                return;
            }

            // el hada da un paso a una celda vecina (o se queda donde esta)
            int celda = celdas.get(paso);
            int anterior = celdas.get(Math.max(0, paso - 1));
            panelLaberinto.caminar(anterior, celda, velocidad());
            if (lineas.get(paso) == -1) {
                panelLaberinto.setActual(celda, List.of());
                etiquetaEstado.setText("Bellman-Ford · el hada explora el laberinto · va en "
                        + laberinto.etiqueta(celda));
                return;
            }

            String mensaje = bitacora.get(lineas.get(paso)).strip();
            var operacion = RELAJACION.matcher(mensaje);
            if (operacion.find()) {
                int origen = laberinto.id(Integer.parseInt(operacion.group(1)) - 1,
                        Integer.parseInt(operacion.group(2)) - 1);
                int destino = laberinto.id(Integer.parseInt(operacion.group(3)) - 1,
                        Integer.parseInt(operacion.group(4)) - 1);
                if (explorados.add(destino)) {
                    panelLaberinto.setVisitados(List.copyOf(explorados));
                }
                panelLaberinto.marcarRelajacion(origen, destino);
            } else {
                panelLaberinto.limpiarMarcas();
            }
            etiquetaEstado.setText("Bellman-Ford · " + mensaje);
        }, () -> {
            panelLaberinto.terminarExploracionConHada();
            if (resultado.cicloNegativo()) {
                etiquetaEstado.setText("Bellman-Ford · ciclo negativo, sin ruta mínima válida.");
            } else if (!resultado.alcanzable()) {
                etiquetaEstado.setText("Bellman-Ford · la entrada " + laberinto.etiqueta(entrada)
                        + " no llega a ninguna salida.");
            } else {
                panelLaberinto.setRuta(ruta);
                panelLaberinto.caminar(resultado.salida(), resultado.salida(), 0);
                mostrarRutaTerminada("Costo total · " + resultado.costo(), "Bellman-Ford",
                        entrada, resultado.salida());
            }
        });
    }

    // kahn solo sirve con grafos dirigidos, si el grafo es no dirigido se avisa y no se hace nada
    private void ejecutarOrdenTopologico() {
        if (!laberinto.grafo().esDirigido()) {
            etiquetaEstado.setText("El orden topológico solo aplica a grafos dirigidos: genera uno tipo DAG o DAG NEGATIVO");
            return;
        }

        // kahn regresa la lista de nodos ya ordenados
        int entrada = nodosEntrada.get(comboEntrada.getSelectedIndex());
        OrdenTopologico.Resultado resultado = new OrdenTopologico().kahn(laberinto);
        List<Integer> orden = resultado.getOrden();

        // con el orden topologico se puede sacar la ruta mas corta desde la entrada:
        // se relajan las aristas de cada nodo siguiendo el orden, una sola pasada (asi se hace en un DAG)
        // y de paso sabemos que celdas se alcanzan desde la entrada (las que tienen distancia)
        long infinito = Long.MAX_VALUE;
        long[] distancia = new long[laberinto.filas() * laberinto.columnas()];
        int[] predecesor = new int[distancia.length];
        Arrays.fill(distancia, infinito);
        Arrays.fill(predecesor, -1);
        distancia[entrada] = 0;
        for (int nodo : orden) {
            if (distancia[nodo] == infinito) {
                continue;
            }
            for (Arista arista : laberinto.grafo().vecinos(nodo)) {
                long nuevo = distancia[nodo] + arista.getPeso();
                if (nuevo < distancia[arista.getDestino()]) {
                    distancia[arista.getDestino()] = nuevo;
                    predecesor[arista.getDestino()] = nodo;
                }
            }
        }
        // la salida alcanzable con menor costo
        int mejorSalida = -1;
        for (int salida : laberinto.salidas()) {
            if (distancia[salida] != infinito && (mejorSalida == -1 || distancia[salida] < distancia[mejorSalida])) {
                mejorSalida = salida;
            }
        }
        List<Integer> ruta = new ArrayList<>();
        if (resultado.esDAG() && mejorSalida != -1) {
            for (int nodo = mejorSalida; nodo != -1; nodo = predecesor[nodo]) {
                ruta.addFirst(nodo);
            }
        }
        int salidaElegida = mejorSalida;

        // igual que en bfs, se arma la caminata del hada: visita en orden topologico
        // solo las celdas que se alcanzan desde la entrada, las demas no se pueden caminar y se saltan
        // celdas.get(i) es a donde se mueve en el paso i
        // hasta.get(i) es la posicion en el orden de la ultima celda a la que ya llego
        List<Integer> celdas = new ArrayList<>();
        List<Integer> hasta = new ArrayList<>();
        Set<Integer> conocidas = new HashSet<>();
        for (int i = 0; i < orden.size(); i++) {
            int nodo = orden.get(i);
            if (distancia[nodo] == infinito) {
                continue;
            }
            conocidas.add(nodo);
            // la entrada siempre es la primera alcanzable, de ahi sale el hada
            if (celdas.isEmpty()) {
                celdas.add(nodo);
                hasta.add(i);
                continue;
            }
            List<Integer> camino = caminoEntre(celdas.getLast(), nodo, conocidas);
            for (int k = 1; k < camino.size(); k++) {
                celdas.add(camino.get(k));
                hasta.add(k == camino.size() - 1 ? i : hasta.getLast());
            }
        }
        panelLaberinto.empezarExploracionConHada(entrada);

        animar(celdas.size() + ruta.size(), paso -> {
            // segunda parte: el hada desaparece y el muñeco recorre la ruta mas corta
            if (paso >= celdas.size()) {
                panelLaberinto.terminarExploracionConHada();
                int pasoRuta = paso - celdas.size();
                mostrarPasoDeRuta(ruta, pasoRuta);
                etiquetaEstado.setText("Kahn: ruta mas corta usando el orden topologico, paso " + (pasoRuta + 1)
                        + " de " + ruta.size() + " · costo " + distancia[salidaElegida]);
                return;
            }
            // primera parte: el hada da un paso a una celda vecina, nunca brinca
            int celda = celdas.get(paso);
            int anterior = celdas.get(Math.max(0, paso - 1));
            panelLaberinto.caminar(anterior, celda, velocidad());

            // se escriben los numeros del orden solo en las celdas a las que el hada ya llego
            // las que no se alcanzan quedan con -1 para que no se dibujen todavia
            List<Integer> mostrados = new ArrayList<>();
            for (int j = 0; j <= hasta.get(paso); j++) {
                mostrados.add(distancia[orden.get(j)] == infinito ? -1 : orden.get(j));
            }
            panelLaberinto.setOrdenTopologico(mostrados);

            boolean acabaDeLlegar = paso == 0 || !hasta.get(paso).equals(hasta.get(paso - 1));
            if (!acabaDeLlegar) {
                panelLaberinto.setActual(celda, List.of());
                etiquetaEstado.setText("Kahn: el hada va hacia la siguiente celda del orden · va en "
                        + laberinto.etiqueta(celda));
                return;
            }
            List<Integer> vecinos = obtenerVecinos(celda);
            panelLaberinto.setActual(celda, vecinos);
            etiquetaEstado.setText("Kahn: se saca " + laberinto.etiqueta(celda) + " (posicion " + (hasta.get(paso) + 1)
                    + ") y resta 1 al grado de entrada de sus vecinos " + laberinto.lista(vecinos));
            // al terminar, si es dag cada celda muestra su posicion en el orden (tambien las que no se alcanzaban)
            // si no, se avisa cuantos nodos quedaron sin ordenar por culpa de un ciclo
        }, () -> {
            panelLaberinto.terminarExploracionConHada();
            panelLaberinto.setOrdenTopologico(orden);
            if (!resultado.esDAG()) {
                etiquetaEstado.setText("El grafo tiene ciclos: " + resultado.getNodosEnCiclo() + " nodos sin ordenar");
            } else if (ruta.isEmpty()) {
                etiquetaEstado.setText("Orden topológico (Kahn) de " + orden.size()
                        + " nodos · desde " + laberinto.etiqueta(entrada) + " no se llega a ninguna salida");
            } else {
                panelLaberinto.setRuta(ruta);
                panelLaberinto.caminar(salidaElegida, salidaElegida, 0);
                mostrarRutaTerminada("Costo total · " + distancia[salidaElegida],
                        "Kahn · " + orden.size() + " nodos", entrada, salidaElegida);
            }
        });
    }
}
