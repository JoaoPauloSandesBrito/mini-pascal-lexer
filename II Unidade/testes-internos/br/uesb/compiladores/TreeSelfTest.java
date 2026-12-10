package br.uesb.compiladores;

import br.uesb.compiladores.parser.*;
import br.uesb.compiladores.gui.TreeViewNode;
import java.util.*;
import java.nio.file.*;

/** Compara identidades de nós: igualdade só de rótulos não prova sincronização. */
public final class TreeSelfTest {
    static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);}
    static String shape(TreeViewNode n){return n.label()+n.children().stream().map(TreeSelfTest::shape).toList();}
    public static void main(String[] args)throws Exception{
        var rules=Grammar.miniPascal().productions();
        int shifts=0,reduces=0;
        try(var stream=Files.list(Path.of("testes"))){
            for(var file:stream.sorted().toList()){
                var history=new ArrayList<ParseStep>();var a=CompilerAnalysis.run(Files.readString(file),history);
                List<SyntaxNode> previous=List.of();
                for(int i=0;i<history.size();i++){
                    var s=history.get(i);
                    check(s.after().symbols().equals(s.forest().stream().map(SyntaxNode::symbol).toList()),"pilha");
                    if(s.op()==ParseStep.Op.SHIFT){
                        var leaf=s.forest().get(s.forest().size()-1);
                        check(leaf.children().isEmpty()&&leaf.token().lexeme().equals(s.before().lookahead().replace(" [inserido]","")),"SHIFT");
                        shifts++;
                    }
                    if(s.op()==ParseStep.Op.REDUCE){
                        var rule=rules.get(Integer.parseInt(s.action().substring(7)));var n=s.pending();
                        check(n.symbol().equals(rule.left())&&n.children().stream().map(SyntaxNode::symbol).toList().equals(rule.right()),"produção");
                        for(int k=0;k<n.children().size();k++)check(n.child(k)==previous.get(previous.size()-n.children().size()+k),"ordem");
                        if(n.empty())check(TreeViewNode.cst(n).children().get(0).label().equals("ε"),"vazio");
                        var next=history.get(i+1).forest();check(next.get(next.size()-1)==n,"GOTO");reduces++;
                    }
                    previous=s.forest();
                }
                if(a.syntax().accepted()){
                    check(a.syntax().root()==previous.get(0),"raiz real");check(TreeViewNode.ast(a.syntax().root()).label().equals("Programa"),"AST");
                }else check(a.syntax().root()==null,"árvore inválida não é final");
            }
        }
        String program="program p; var x:integer; begin x:=9-4-2*3; end.";
        var a=CompilerAnalysis.run(program);
        check(shape(TreeViewNode.ast(a.syntax().root())).contains("-[-[9[], 4[]], *[2[], 3[]]]"),"associatividade e precedência");
        var h=new ArrayList<ParseStep>();var bad=CompilerAnalysis.run("program p; begin x :=",h);
        var last=h.get(h.size()-1);check(!bad.syntax().accepted()&&last.op()==ParseStep.Op.ERROR&&!last.forest().isEmpty(),"floresta parcial");
        System.out.println("Árvores: "+shifts+" deslocamentos e "+reduces+" reduções conferidos.");
    }
}
