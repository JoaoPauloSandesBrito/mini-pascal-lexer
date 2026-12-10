package br.uesb.compiladores.gui;

import br.uesb.compiladores.parser.ParseStep;
import br.uesb.compiladores.parser.ParseStep.Config;
import br.uesb.compiladores.parser.ParseStep.Op;
import java.awt.*;
import java.util.List;
import javax.swing.*;
import javax.swing.table.*;
import javax.swing.text.*;

/** Reproduz um histórico pronto; navegar não volta a executar o parser. */
public final class TracePanel extends JPanel {
    private List<ParseStep> steps = List.of();
    private final String[] columns = {"Passo","Pilha de estados","Pilha de símbolos","Entrada restante",
            "Lookahead","ACTION","Produção","GOTO","Descrição"};
    private final AbstractTableModel model = new AbstractTableModel() {
        public int getRowCount() { return steps.size(); }
        public int getColumnCount() { return columns.length; }
        public String getColumnName(int col) { return columns[col]; }
        public Object getValueAt(int row, int col) {
            ParseStep s = steps.get(row);
            Config c = s.before();
            return switch (col) {
                case 0 -> s.number(); case 1 -> c.states(); case 2 -> c.symbols();
                case 3 -> preview(c.remaining()); case 4 -> c.lookahead();
                case 5 -> s.action(); case 6 -> s.production(); case 7 -> s.goTo();
                default -> s.description();
            };
        }
    };
    private final JTable table = new JTable(model);
    private final JTextPane detail = new JTextPane();
    private final JButton first = new JButton("Primeiro"), prev = new JButton("Anterior"),
            next = new JButton("Próximo"), last = new JButton("Último"),
            play = new JButton("Reproduzir"), pause = new JButton("Pausar");
    private final Timer timer = new Timer(700, e -> move(table.getSelectedRow()+1));

    public TracePanel() {
        super(new BorderLayout(3,3));
        JPanel nav = new JPanel(new GridLayout(1,4));
        for (JButton b : List.of(first,prev,next,last)) nav.add(b);
        JPanel playback = new JPanel(new FlowLayout(FlowLayout.LEFT,4,1));
        playback.add(play); playback.add(pause); playback.add(new JLabel("Velocidade:"));
        JComboBox<String> speed = new JComboBox<>(new String[]{"0,5×","1×","2×","4×"});
        speedBox=speed; speed.setSelectedIndex(1); playback.add(speed);
        speed.addActionListener(e -> {
            int delay = 1400 >> speed.getSelectedIndex();
            timer.setDelay(delay); timer.setInitialDelay(delay);
        });
        JPanel controls = new JPanel(new GridLayout(2,1)); controls.add(nav); controls.add(playback);
        add(controls,BorderLayout.NORTH);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        int[] widths = {50,145,180,230,100,110,265,190,440};
        for (int i=0;i<widths.length;i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        table.getColumnModel().getColumn(5).setCellRenderer(new DefaultTableCellRenderer() {
            public Component getTableCellRendererComponent(JTable t,Object value,boolean sel,boolean focus,int row,int col) {
                super.getTableCellRendererComponent(t,value,sel,focus,row,col);
                Color op = Theme.operation(steps.get(row).op());
                setBackground(sel ? Theme.SELECT : Theme.BG); setForeground(sel ? Theme.WHITE : op);
                setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,3,0,0,op),
                        BorderFactory.createEmptyBorder(0,5,0,0))); return this;
            }
        });
        detail.setEditable(false); detail.setFont(Theme.CODE); detail.setMargin(new Insets(8,10,8,10));
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,new JScrollPane(table),new JScrollPane(detail));
        split.setResizeWeight(.48); split.setDividerLocation(180); add(split);
        table.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showStep(); });
        first.addActionListener(e -> move(0)); prev.addActionListener(e -> move(table.getSelectedRow()-1));
        next.addActionListener(e -> move(table.getSelectedRow()+1)); last.addActionListener(e -> move(steps.size()-1));
        play.addActionListener(e -> { if (table.getSelectedRow()==steps.size()-1) move(0); timer.start(); buttons(); });
        pause.addActionListener(e -> { timer.stop(); buttons(); });
        buttons();
    }

    public void load(List<ParseStep> history) {
        timer.stop(); table.clearSelection(); steps = List.copyOf(history);
        model.fireTableDataChanged(); detail.setText("");
        if (!steps.isEmpty()) move(0);
        buttons();
    }
    java.util.function.IntConsumer onStep = row -> {};
    void move(int row) {
        if (row<0 || row>=steps.size()) return;
        table.setRowSelectionInterval(row,row);
        table.scrollRectToVisible(table.getCellRect(row,0,true));
    }
    private void buttons() {
        int row = table.getSelectedRow();
        boolean more = row>=0 && row+1<steps.size();
        if (!more) timer.stop();
        first.setEnabled(row>0); prev.setEnabled(row>0); next.setEnabled(more); last.setEnabled(more);
        play.setEnabled(steps.size()>1 && !timer.isRunning()); pause.setEnabled(timer.isRunning());
    }
    private static String preview(List<String> input) {
        int n = Math.min(12,input.size());
        return String.join(" ",input.subList(0,n)) + (n<input.size() ? " …" : "");
    }
    void playTrace(){play.doClick(0);}
    void pauseTrace(){pause.doClick(0);}
    private JComboBox<String> speedBox;
    void speedTrace(int i){speedBox.setSelectedIndex(i);}
    private void showStep() {
        buttons();
        int row = table.getSelectedRow();
        if (row<0 || row>=steps.size()) return;
        onStep.accept(row);
        ParseStep s = steps.get(row);
        detail.setText("");
        write("Passo "+s.number()+" · "+s.action()+"   "+s.description()+"\n",Theme.operation(s.op()));
        configuration("ANTES",s.before(),s.after(),s);
        configuration("DEPOIS",s.after(),s.before(),s);
        detail.setCaretPosition(0);
    }
    // Só o sufixo das pilhas muda. Na entrada, a recuperação pode inserir
    // um token sem avançar o cursor; por isso comparamos também os tamanhos.
    private void configuration(String title,Config c,Config other,ParseStep step) {
        write("\n"+title+"   (base → topo)\n",Theme.TEXT);
        line("Estados",c.states(),Math.min(c.states().size(),other.states().size()),step);
        line("Símbolos",c.symbols(),Math.min(c.symbols().size(),other.symbols().size()),step);
        List<String> input = c.remaining();
        write("Entrada: ",null);
        int changed = Math.max(0,input.size()-other.remaining().size());
        if (changed>0) write(String.join(" ",input.subList(0,changed))+" ",Theme.operation(step.op()));
        write(String.join(" ",input.subList(changed,input.size()))+"\n",null);
    }
    private void line(String name,List<?> items,int common,ParseStep step) {
        write(name+": ",null);
        for (int i=0;i<items.size();i++) write(" "+items.get(i)+" ",i>=common?Theme.operation(step.op()):null);
        write(items.isEmpty()?"∅\n":"\n",null);
    }
    private void write(String text,Color bg) {
        var style = new SimpleAttributeSet();
        StyleConstants.setForeground(style,bg==null ? Theme.TEXT : bg);
        if (bg!=null) { StyleConstants.setBackground(style,Theme.PANEL); StyleConstants.setBold(style,true); }
        StyledDocument doc = detail.getStyledDocument();
        try { doc.insertString(doc.getLength(),text,style); }
        catch (BadLocationException ex) { throw new IllegalStateException(ex); }
    }
}
