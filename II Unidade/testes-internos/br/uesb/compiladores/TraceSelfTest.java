package br.uesb.compiladores;

import br.uesb.compiladores.parser.*;
import br.uesb.compiladores.gui.TracePanel;
import java.nio.file.*;
import java.util.*;
import javax.swing.*;
import java.awt.Component;
import java.awt.Container;
import static br.uesb.compiladores.parser.ParseStep.Op.*;

public final class TraceSelfTest {
    private static void check(boolean ok,String label) {
        if (!ok) throw new AssertionError(label);
    }
    private static <T> T last(List<T> l) { return l.get(l.size()-1); }
    public static void main(String[] args) throws Exception {
        SlrTable table = new SlrParser().table();
        var productions = Grammar.miniPascal().productions();
        var steps = new ArrayList<ParseStep>();
        Set<ParseStep.Op> seen = EnumSet.noneOf(ParseStep.Op.class);
        int total = 0;
        try (var files = Files.list(Path.of("testes"))) {
            for (Path file : files.sorted().toList()) {
                String source = Files.readString(file);
                var result = CompilerAnalysis.run(source,steps);
                check(result.summary().equals(CompilerAnalysis.run(source).summary()),"diagnósticos");
                check(steps.get(0).op()==INICIAL && steps.get(0).before().states().equals(List.of(0)),"reinício");
                int reductions=0;
                for (int i=0;i<steps.size();i++) {
                    var s = steps.get(i); var a=s.before(); var b=s.after(); seen.add(s.op());
                    check(s.number()==i+1 && (i==0 || a.equals(steps.get(i-1).after())),"continuidade");
                    check(b.states().size()==b.symbols().size()+1,"pilhas paralelas");
                    int top=last(a.states());
                    switch(s.op()) {
                        case SHIFT -> {
                            check(b.cursor()==a.cursor()+1 && b.states().subList(0,a.states().size()).equals(a.states()),"deslocamento");
                            var action=table.actions().get(top).get(last(b.symbols()));
                            check(action.kind()==SlrTable.Kind.SHIFT && action.value()==last(b.states()),"ACTION real");
                        }
                        case REDUCE -> {
                            var p=productions.get(Integer.parseInt(s.action().substring(7)));
                            check(p.toString().equals(s.production()) && steps.get(i+1).op()==GOTO,"produção e GOTO");
                            check(a.symbols().subList(b.symbols().size(),a.symbols().size()).equals(p.right()),"lado direito");
                            check(b.states().equals(a.states().subList(0,a.states().size()-p.right().size()))
                                    && a.remaining().equals(b.remaining()),"redução não consome");
                            reductions++;
                        }
                        case GOTO -> check(table.transitions().get(top).get(last(b.symbols())).equals(last(b.states()))
                                && b.cursor()==a.cursor(),"GOTO real");
                        case ACCEPT -> check(a.equals(b) && a.lookahead().equals("$"),"fim");
                        case ERROR -> check(s.description().contains("esperado:"),"diagnóstico no histórico");
                        default -> { }
                    }
                }
                check(reductions==result.syntax().reductions(),"contagem original");
                if (file.getFileName().toString().startsWith("teste04"))
                    check(steps.stream().anyMatch(s -> s.op()==ERROR && s.after().lookahead().contains("[inserido]")),"recuperação");
                total+=steps.size();
            }
        }
        check(seen.size()==ParseStep.Op.values().length,"cobertura de operações");
        CompilerAnalysis.run("program p; begin writeln; end.",steps);
        try { steps.get(0).before().states().add(9); throw new AssertionError("pilha mutável"); }
        catch (UnsupportedOperationException expected) { }
        SwingUtilities.invokeAndWait(() -> {
            var panel=new TracePanel(); panel.load(steps);
            var controls=new ArrayList<Component>(); collect(panel,controls);
            JTable grid=(JTable)controls.stream().filter(JTable.class::isInstance).findFirst().orElseThrow();
            check(grid.getColumnCount()==9 && grid.getSelectedRow()==0,"tabela");
            for (String name:List.of("Último","Primeiro","Próximo","Anterior","Reproduzir","Pausar")) {
                var button=controls.stream().filter(JButton.class::isInstance).map(JButton.class::cast)
                        .filter(b -> name.equals(b.getText())).findFirst().orElseThrow();
                check(button.isEnabled(),name); button.doClick(0);
                if (name.equals("Último")) check(grid.getSelectedRow()==steps.size()-1,name);
                if (name.equals("Próximo")) check(grid.getSelectedRow()==1,name);
            }
            grid.setRowSelectionInterval(3,3);
            check(controls.stream().filter(JTextPane.class::isInstance).map(JTextPane.class::cast)
                    .anyMatch(p -> p.getText().contains("Passo 4")),"seleção direta");
            panel.load(List.of()); check(grid.getRowCount()==0,"limpeza");
        });
        System.out.println("Rastreamento conferido: "+total+" passos nos arquivos de teste; controles Swing OK.");
    }
    private static void collect(Container parent,List<Component> result) {
        for (Component c:parent.getComponents()) { result.add(c); if(c instanceof Container child) collect(child,result); }
    }
}
