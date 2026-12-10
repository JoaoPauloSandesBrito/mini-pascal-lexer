package br.uesb.compiladores.gui;

import br.uesb.compiladores.CompilerAnalysis;
import br.uesb.compiladores.parser.*;
import br.uesb.compiladores.lexer.Token;
import java.awt.*;
import java.awt.event.*;
import java.io.File;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.text.*;

/** CST e AST finais ou floresta da pilha real no passo selecionado. */
final class TreePanel extends JPanel {
    private final TreeCanvas canvas=new TreeCanvas();
    private final JTextArea info=new JTextArea(4,20);
    private final JLabel status=new JLabel("Aguardando análise.");
    private final JComboBox<String> mode=new JComboBox<>(new String[]{"CST completa","AST","Construção passo a passo"});
    private final CodeEditor editor; private final TracePanel trace;
    private List<ParseStep> steps=List.of(); private CompilerAnalysis result;
    // Construídas na tarefa de análise, as projeções são reutilizadas durante o replay.
    static final class Models {
        final Map<SyntaxNode,TreeViewNode> concrete=new IdentityHashMap<>();
        final TreeViewNode abstractRoot;
        Models(CompilerAnalysis a,List<ParseStep> history){
            for(var s:history){
                if(s.op()==ParseStep.Op.SHIFT) TreeViewNode.cst(s.forest().get(s.forest().size()-1),concrete);
                if(s.pending()!=null) TreeViewNode.cst(s.pending(),concrete);
            }
            abstractRoot=a.syntax().accepted()?TreeViewNode.ast(a.syntax().root()):null;
        }
    }
    private Models models;
    private int index; private Object mark; private JDialog full;
    TreePanel(CodeEditor editor,TracePanel trace){
        super(new BorderLayout());this.editor=editor;this.trace=trace;
        JPanel tools=new JPanel(new FlowLayout(FlowLayout.LEFT,3,2));
        tools.add(mode); JButton view=new JButton("Visualização ▾");tools.add(view);
        var menu=new JPopupMenu();
        item(menu,"Aumentar zoom",()->canvas.scale(canvas.zoom*1.25));
        item(menu,"Diminuir zoom",()->canvas.scale(canvas.zoom/1.25));
        item(menu,"Ajustar à janela",canvas::fit);item(menu,"Centralizar raiz",canvas::center);
        item(menu,"Expandir tudo",()->{canvas.closed.clear();canvas.scheduleLayout();});
        item(menu,"Recolher tudo",()->{canvas.closed.clear();var pending=new ArrayDeque<>(canvas.roots);while(!pending.isEmpty()){var n=pending.pop();if(!n.children().isEmpty()){canvas.closed.add(n);pending.addAll(n.children());}}canvas.scheduleLayout();});
        item(menu,"Restaurar",()->{canvas.closed.clear();canvas.scale(1);canvas.scheduleLayout();canvas.center();});
        item(menu,"Tela cheia / voltar",this::fullscreen);item(menu,"Exportar PNG completo",this::export);
        view.addActionListener(e->menu.show(view,0,view.getHeight()));
        JPanel nav=new JPanel(new FlowLayout(FlowLayout.LEFT,2,1));
        for(String s:List.of("Início","Anterior","Próximo","Reproduzir","Pausar")){
            JButton b=new JButton(s);nav.add(b);b.addActionListener(e->{
                if(steps.isEmpty())return;mode.setSelectedIndex(2);
                switch(s){case "Início" -> trace.move(0);case "Anterior" -> trace.move(index-1);
                    case "Próximo" -> trace.move(index+1);case "Reproduzir" -> trace.playTrace();default -> trace.pauseTrace();}
            });
        }
        var speed=new JComboBox<>(new String[]{"0,5×","1×","2×","4×"});speed.setSelectedIndex(1);nav.add(speed);
        speed.addActionListener(e->trace.speedTrace(speed.getSelectedIndex()));
        JPanel top=new JPanel(new GridLayout(0,1));top.add(tools);top.add(nav);top.add(status);add(top,BorderLayout.NORTH);
        info.setEditable(false);info.setLineWrap(true);info.setWrapStyleWord(true);
        add(new JScrollPane(canvas));add(new JScrollPane(info),BorderLayout.SOUTH);
        mode.addActionListener(e->{clearSelection();canvas.closed.clear();refresh();});
        trace.onStep=i->{index=i;if(mode.getSelectedIndex()==2)refresh();};
        canvas.pick=this::describe;
    }
    private void item(JPopupMenu menu,String text,Runnable action){menu.add(text).addActionListener(e->action.run());}
    void load(CompilerAnalysis a,List<ParseStep> history,Models views){
        models=views;
        result=a;steps=List.copyOf(history);index=0;clearSelection();canvas.closed.clear();refresh();
    }
    private void clearSelection(){
        if(mark!=null)editor.getHighlighter().removeHighlight(mark);
        mark=null;canvas.selected=null;info.setText("");
    }
    private void refresh(){
        clearSelection();
        if(result==null||steps.isEmpty()){canvas.roots=List.of();status.setText("Aguardando análise.");}
        else {
            boolean replay=mode.getSelectedIndex()==2, clean=result.syntax().accepted();
            ParseStep s=steps.get(replay?index:steps.size()-1);
            var forest=new ArrayList<TreeViewNode>();
            if(!replay && clean)forest.add(mode.getSelectedIndex()==1?models.abstractRoot:models.concrete.get(result.syntax().root()));
            else {
                for(var root:s.forest())forest.add(models.concrete.get(root));
                if(s.pending()!=null)forest.add(models.concrete.get(s.pending()));
            }
            canvas.roots=forest;
            status.setForeground(clean?Theme.TEXT:Theme.ERROR);
            status.setText((clean?"":"Incompleta · ")+(replay?s.number()+"/"+steps.size()+" · "+s.action()+
                    (s.pending()!=null?" · pai à direita, aguardando GOTO":""):clean?"Raiz: PROG":"CST parcial após recuperação"));
        }
        canvas.scheduleLayout();
    }
    private void describe(TreeViewNode v){
        clearSelection();canvas.selected=v;var n=v.origin();Token t=n.token();boolean term=TreeViewNode.terminal(n);
        String rule=n.children().stream().map(SyntaxNode::symbol).collect(java.util.stream.Collectors.joining(" "));
        String type=switch(t.type()){case NUMERO_INTEIRO -> "integer";case NUMERO_REAL -> "real";case CONSTANTE_STRING -> "string";case CONSTANTE_CHAR -> "char";default -> "—";};
        if(term && n.symbol().equals("ID")) for(var symbol:result.semantics().symbols().values())
            if(symbol.line()==t.line()&&symbol.name().equalsIgnoreCase(t.lexeme()))type=symbol.type().toString();
        info.setText(n.symbol()+" · "+(term?"Terminal":"Não terminal")+" · filhos na visão: "+v.children().size()+
                "\n"+(term?"Lexema: "+t.lexeme():"Produção: "+n.symbol()+" → "+(rule.isEmpty()?"ε":rule))+
                "\nLinha "+t.line()+", coluna "+t.column()+" · tipo: "+(term?type:"—"));
        // Um nó vazio guarda a posição do lookahead, mas não ocupa caracteres.
        var todo=new ArrayDeque<SyntaxNode>();todo.push(n);Token first=null,last=null;
        while(!todo.isEmpty()){var cur=todo.pop();if(TreeViewNode.terminal(cur)){if(first==null)first=cur.token();last=cur.token();}
            else for(int i=cur.children().size()-1;i>=0;i--)todo.push(cur.child(i));}
        if(first==null)return;
        try{
            int start=offset(first),end=offset(last)+last.lexeme().length();
            if(!editor.getDocument().getText(offset(last),last.lexeme().length()).equals(last.lexeme()))return;
            mark=editor.getHighlighter().addHighlight(start,end,new DefaultHighlighter.DefaultHighlightPainter(Theme.SELECT));
            var rect=editor.modelToView2D(start);if(rect!=null)editor.scrollRectToVisible(rect.getBounds());
        }catch(BadLocationException ignored){/* Token inserido pela recuperação, sem trecho no editor. */}
    }
    private int offset(Token t){return editor.getDocument().getDefaultRootElement().getElement(t.line()-1).getStartOffset()
            +t.column()-1+(t.line()==1&&editor.source().startsWith("\uFEFF")?1:0);}
    private void fullscreen(){
        if(full!=null){full.dispose();return;}
        JTabbedPane tabs=(JTabbedPane)getParent();int slot=tabs.indexOfComponent(this);tabs.setComponentAt(slot,new JPanel());
        Window owner=SwingUtilities.getWindowAncestor(tabs);full=new JDialog(owner);full.setUndecorated(true);
        full.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);full.setContentPane(this);
        full.setBounds(owner.getGraphicsConfiguration().getBounds());
        full.addWindowListener(new WindowAdapter(){public void windowClosed(WindowEvent e){full=null;tabs.setComponentAt(slot,TreePanel.this);tabs.setSelectedIndex(slot);}});
        full.getRootPane().registerKeyboardAction(e->full.dispose(),KeyStroke.getKeyStroke("ESCAPE"),JComponent.WHEN_IN_FOCUSED_WINDOW);
        full.setVisible(true);
    }
    private void export(){
        if(canvas.roots.isEmpty())return;JFileChooser chooser=new JFileChooser();chooser.setSelectedFile(new File("arvore.png"));
        if(chooser.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION)return;
        File f=chooser.getSelectedFile();if(f.exists()&&JOptionPane.showConfirmDialog(this,"Substituir o arquivo?","PNG",JOptionPane.YES_NO_OPTION)!=0)return;
        var roots=List.copyOf(canvas.roots);
        new SwingWorker<Void,Void>(){
            protected Void doInBackground()throws Exception{TreeCanvas.export(roots,f);return null;}
            protected void done(){try{get();status.setText("PNG salvo: "+f.getName());}catch(Exception e){JOptionPane.showMessageDialog(TreePanel.this,"Falha ao exportar: "+e.getMessage());}}
        }.execute();
    }
}
