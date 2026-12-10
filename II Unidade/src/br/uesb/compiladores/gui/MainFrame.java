package br.uesb.compiladores.gui;

import br.uesb.compiladores.CompilerAnalysis;
import br.uesb.compiladores.io.AnalysisFileService;
import br.uesb.compiladores.lexer.Token;
import br.uesb.compiladores.semantic.Symbol;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.event.*;
import javax.swing.filechooser.FileNameExtensionFilter;

import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Editor e resultados compartilham a mesma análise usada pela linha de comando. */
public final class MainFrame extends JFrame {
    private final CodeEditor source = new CodeEditor();
    private final JTextArea result = area(false);
    private final DefaultTableModel tokens = model("Linha","Coluna","Lexema","Token","Observação");
    private final DefaultTableModel symbols = model("Nome qualificado","Categoria","Tipo","Linha");
    private final JTabbedPane tabs = new JTabbedPane();
    private final TracePanel trace = new TracePanel();
    private final JLabel status = new JLabel("Abra um arquivo .txt ou digite o programa.");
    private final JButton save = new JButton("Salvar diagnóstico");
    private final TreePanel tree=new TreePanel(source,trace);
    private long revision;
    private Path current;
    public MainFrame() {
        super("Mini_Pascal — Unidade II");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        JPanel header = new JPanel(new BorderLayout());
        header.setBorder(new EmptyBorder(12,16,12,16)); header.setBackground(Theme.BAR);
        JLabel title = new JLabel("Mini_Pascal  |  Análise sintática e semântica");
        title.setFont(Theme.UI.deriveFont(Font.BOLD,17f)); title.setForeground(Theme.TEXT);
        header.add(title);
        JButton open = new JButton("Abrir .txt"); JButton analyze = new JButton("Analisar");
        analyze.setBackground(Theme.ACCENT); analyze.setForeground(Theme.WHITE);
        analyze.setMnemonic('A'); analyze.setToolTipText("Executa as três etapas da análise");
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT,8,7));
        actions.add(open); actions.add(analyze); actions.add(save); save.setEnabled(false);
        JPanel top = new JPanel(new BorderLayout()); top.add(header,BorderLayout.NORTH); top.add(actions,BorderLayout.SOUTH);
        tabs.addTab("Diagnósticos",new JScrollPane(result));
        tabs.addTab("Tokens",new JScrollPane(new JTable(tokens)));
        tabs.addTab("Símbolos",new JScrollPane(new JTable(symbols)));
        tabs.addTab("Rastreamento SLR(1)",trace);
        tabs.addTab("Árvore Sintática",tree);
        JScrollPane editor = new JScrollPane(source);
        editor.setBorder(BorderFactory.createTitledBorder("Código-fonte"));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT,editor,tabs);
        split.setResizeWeight(0.48); split.setDividerLocation(440);
        status.setBorder(new EmptyBorder(8,12,8,12));
        add(top,BorderLayout.NORTH); add(split); add(status,BorderLayout.SOUTH);
        setSize(1020,650); setMinimumSize(new Dimension(720,460)); setLocationByPlatform(true);
        open.addActionListener(e -> open()); analyze.addActionListener(e -> analyze()); save.addActionListener(e -> save());
        getRootPane().setDefaultButton(analyze);
        source.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { invalidateResults(); }
            public void removeUpdate(DocumentEvent e) { invalidateResults(); }
            public void changedUpdate(DocumentEvent e) { /* Colorir não altera o programa. */ }
        });
    }
    private static JTextArea area(boolean editable) {
        JTextArea a = new JTextArea(); a.setEditable(editable); a.setTabSize(4);
        a.setFont(Theme.CODE); a.setMargin(new Insets(8,8,8,8));
        if (!editable) { a.setLineWrap(true); a.setWrapStyleWord(true); }
        return a;
    }
    private static DefaultTableModel model(String... cols) {
        return new DefaultTableModel(cols,0) {
            public boolean isCellEditable(int row,int col) { return false; }
        };
    }
    private void invalidateResults() {
        revision++; tree.load(null,java.util.List.of(),null);
        trace.load(java.util.List.of());
        // Nunca mostrar o diagnóstico do arquivo anterior ao lado de texto novo.
        result.setText(""); tokens.setRowCount(0); symbols.setRowCount(0); save.setEnabled(false);
        status.setText("Texto alterado. Clique em Analisar.");
    }
    private JFileChooser chooser() {
        Path examples = Path.of("testes");
        JFileChooser c = new JFileChooser(current != null ? current.toAbsolutePath().getParent().toFile()
                : Files.isDirectory(examples) ? examples.toFile() : null);
        c.setFileFilter(new FileNameExtensionFilter("Mini_Pascal (*.txt)","txt")); return c;
    }
    private void open() {
        JFileChooser c = chooser(); if (c.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            Path p = c.getSelectedFile().toPath(); String text = AnalysisFileService.read(p);
            current = p; source.setText(text); source.setCaretPosition(0); invalidateResults();
            status.setText("Arquivo aberto: " + p.getFileName() + ". Clique em Analisar.");
        } catch (IOException ex) { fail(ex); }
    }
    private void analyze() {
        trace.load(java.util.List.of());
        var steps = new java.util.ArrayList<br.uesb.compiladores.parser.ParseStep>();
        long version=++revision; String text=source.source();
        tree.load(null,java.util.List.of(),null); status.setText("Analisando…");
        new SwingWorker<CompilerAnalysis,Void>() {
            private TreePanel.Models views;
            protected CompilerAnalysis doInBackground(){var a=CompilerAnalysis.run(text,steps);views=new TreePanel.Models(a,steps);return a;}
            protected void done(){
                if(version!=revision)return; // Uma edição posterior tornou o resultado obsoleto.
                try{present(get(),steps,views);}catch(Exception e){fail(e);}
            }
        }.execute();
    }
    private void present(CompilerAnalysis a,java.util.List<br.uesb.compiladores.parser.ParseStep> steps,TreePanel.Models views){
        tree.load(a,steps,views);
        trace.load(steps);
        tokens.setRowCount(0); symbols.setRowCount(0);
        for (Token t : a.tokens()) tokens.addRow(new Object[]{t.line(),t.column(),t.lexeme(),t.type().descricao(),t.message()});
        a.semantics().symbols().forEach((name,s) -> symbols.addRow(new Object[]{name,kind(s.kind()),
                s.kind() == Symbol.Kind.PROCEDURE ? "—" : s.type().name().toLowerCase(java.util.Locale.ROOT),s.line()}));
        result.setForeground(a.ok() ? Theme.TYPE : Theme.ERROR);
        result.setText(a.summary()); result.setCaretPosition(0); tabs.setSelectedIndex(0); save.setEnabled(true);
        status.setText(a.ok() ? "Análise concluída: OK." : a.diagnostics().size() + " diagnóstico(s).");
    }
    private static String kind(Symbol.Kind k) {
        return switch (k) {
            case CONSTANT -> "constante"; case VARIABLE -> "variável";
            case PARAMETER -> "parâmetro"; case PROCEDURE -> "procedimento";
        };
    }
    private void save() {
        JFileChooser c = chooser(); c.setSelectedFile(new java.io.File("diagnostico.txt"));
        if (c.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            Path p = c.getSelectedFile().toPath();
            if (Files.exists(p)) {
                if (current != null && Files.isSameFile(current,p)) throw new IOException("Escolha um arquivo diferente do fonte.");
                if (JOptionPane.showConfirmDialog(this,"Substituir " + p.getFileName() + "?","Salvar",
                        JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            }
            Files.writeString(p,result.getText()+System.lineSeparator(),StandardCharsets.UTF_8);
            status.setText("Diagnóstico salvo em " + p.getFileName() + ".");
        } catch (IOException ex) { fail(ex); }
    }
    private void fail(Exception ex) { JOptionPane.showMessageDialog(this,ex.getMessage(),"Falha",JOptionPane.ERROR_MESSAGE); }
}
